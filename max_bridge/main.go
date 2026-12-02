package main

import (
	"bytes"
	"context"
	"crypto/subtle"
	"encoding/json"
	"fmt"
	"net"
	"net/http"
	"os"
	"os/exec"
	"os/signal"
	"path/filepath"
	"strings"
	"syscall"
	"time"
)

type chatRequest struct {
	Prompt           string `json:"prompt"`
	AutoApproveTools bool   `json:"autoApproveTools"`
}

type chatResponse struct {
	Reply     string `json:"reply,omitempty"`
	Error     string `json:"error,omitempty"`
	ElapsedMs int64  `json:"elapsedMs"`
}

type fileItem struct {
	Name  string `json:"name"`
	IsDir bool   `json:"isDir"`
	Size  int64  `json:"size"`
}

func main() {
	token := strings.TrimSpace(os.Getenv("MAX_BRIDGE_TOKEN"))
	if token == "" {
		fmt.Fprintln(os.Stderr, "MAX_BRIDGE_TOKEN is required")
		os.Exit(1)
	}

	agyBin := strings.TrimSpace(os.Getenv("MAX_AGY_BIN"))
	homeDir := strings.TrimSpace(os.Getenv("HOME"))
	if homeDir == "" {
		homeDir = "."
	}
	workspace := strings.TrimSpace(os.Getenv("MAX_WORKSPACE"))
	if workspace == "" {
		workspace = filepath.Join(homeDir, "workspace")
	}
	_ = os.MkdirAll(workspace, 0o755)

	port := strings.TrimSpace(os.Getenv("MAX_BRIDGE_PORT"))
	if port == "" {
		port = "0"
	}

	ln, err := net.Listen("tcp", "127.0.0.1:"+port)
	if err != nil {
		fmt.Fprintf(os.Stderr, "listen error: %v\n", err)
		os.Exit(1)
	}

	actualPort := ln.Addr().(*net.TCPAddr).Port
	fmt.Printf("BRIDGE_PORT=%d\n", actualPort)
	_ = os.Stdout.Sync()

	mux := http.NewServeMux()

	mux.HandleFunc("/health", func(w http.ResponseWriter, r *http.Request) {
		_, statErr := os.Stat(agyBin)
		writeJSON(w, http.StatusOK, map[string]any{
			"status":       "ok",
			"agyAvailable": agyBin != "" && statErr == nil,
			"workspace":    workspace,
		})
	})

	mux.HandleFunc("/api/chat", requireAuth(token, func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, chatResponse{Error: "method not allowed"})
			return
		}
		var req chatRequest
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 1<<20)).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, chatResponse{Error: "invalid json"})
			return
		}
		prompt := strings.TrimSpace(req.Prompt)
		if prompt == "" {
			writeJSON(w, http.StatusBadRequest, chatResponse{Error: "empty prompt"})
			return
		}
		if agyBin == "" {
			writeJSON(w, http.StatusServiceUnavailable, chatResponse{Error: "agy binary not configured"})
			return
		}

		start := time.Now()
		ctx, cancel := context.WithTimeout(r.Context(), 120*time.Second)
		defer cancel()

		args := []string{}
		convDir := filepath.Join(homeDir, ".gemini", "antigravity", "conversations")
		if entries, err := os.ReadDir(convDir); err == nil && len(entries) > 0 {
			args = append(args, "--continue")
		}
		if req.AutoApproveTools {
			args = append(args, "--dangerously-skip-permissions")
		}
		args = append(args, "-p", prompt, "--output-format", "text", "--disable-slash-commands")

		cmd := exec.CommandContext(ctx, agyBin, args...)
		cmd.Dir = workspace
		cmd.Env = append(os.Environ(), "NO_COLOR=1")

		var outBuf bytes.Buffer
		cmd.Stdout = &outBuf
		cmd.Stderr = &outBuf

		runErr := cmd.Run()
		cleaned := cleanAgyOutput(outBuf.String())
		elapsed := time.Since(start).Milliseconds()

		if runErr != nil && cleaned == "" {
			writeJSON(w, http.StatusInternalServerError, chatResponse{
				Error:     runErr.Error(),
				ElapsedMs: elapsed,
			})
			return
		}
		if cleaned == "" {
			cleaned = "No response from Antigravity."
		}
		writeJSON(w, http.StatusOK, chatResponse{
			Reply:     cleaned,
			ElapsedMs: elapsed,
		})
	}))

	mux.HandleFunc("/api/files", requireAuth(token, func(w http.ResponseWriter, r *http.Request) {
		rel := strings.TrimSpace(r.URL.Query().Get("path"))
		target, err := resolveSandboxed(workspace, rel)
		if err != nil {
			writeJSON(w, http.StatusForbidden, map[string]string{"error": err.Error()})
			return
		}
		entries, err := os.ReadDir(target)
		if err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": err.Error()})
			return
		}
		items := make([]fileItem, 0, len(entries))
		for _, e := range entries {
			info, _ := e.Info()
			var size int64
			if info != nil {
				size = info.Size()
			}
			items = append(items, fileItem{
				Name:  e.Name(),
				IsDir: e.IsDir(),
				Size:  size,
			})
		}
		writeJSON(w, http.StatusOK, map[string]any{"files": items})
	}))

	srv := &http.Server{
		Handler:           mux,
		ReadHeaderTimeout: 10 * time.Second,
	}

	go func() {
		sigCh := make(chan os.Signal, 1)
		signal.Notify(sigCh, syscall.SIGINT, syscall.SIGTERM)
		<-sigCh
		ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
		defer cancel()
		_ = srv.Shutdown(ctx)
	}()

	if err := srv.Serve(ln); err != nil && err != http.ErrServerClosed {
		fmt.Fprintf(os.Stderr, "serve error: %v\n", err)
		os.Exit(1)
	}
}

func requireAuth(expected string, next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		auth := strings.TrimSpace(r.Header.Get("Authorization"))
		const prefix = "Bearer "
		if !strings.HasPrefix(auth, prefix) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		got := strings.TrimPrefix(auth, prefix)
		if subtle.ConstantTimeCompare([]byte(got), []byte(expected)) != 1 {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "forbidden"})
			return
		}
		next(w, r)
	}
}

func resolveSandboxed(root, rel string) (string, error) {
	absRoot, err := filepath.Abs(root)
	if err != nil {
		return "", err
	}
	candidate := absRoot
	if rel != "" && rel != "." {
		candidate = filepath.Join(absRoot, rel)
	}
	absTarget, err := filepath.Abs(candidate)
	if err != nil {
		return "", err
	}
	if absTarget != absRoot && !strings.HasPrefix(absTarget, absRoot+string(filepath.Separator)) {
		return "", fmt.Errorf("path escapes workspace sandbox")
	}
	return absTarget, nil
}

func cleanAgyOutput(raw string) string {
	lines := strings.Split(raw, "\n")
	kept := make([]string, 0, len(lines))
	for _, line := range lines {
		if strings.HasPrefix(line, "ERROR: logging before google.Init:") {
			continue
		}
		if strings.HasPrefix(line, "I") && strings.Contains(line, "server_zerog.go") {
			continue
		}
		kept = append(kept, line)
	}
	return strings.TrimSpace(strings.Join(kept, "\n"))
}

func writeJSON(w http.ResponseWriter, status int, payload any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(payload)
}
