package main

import (
	"embed"
	"fmt"
	"io/fs"
	"mime"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path"
	"path/filepath"
	"runtime"
	"strings"
	"sync/atomic"
	"time"
)

//go:embed all:web
var embeddedWeb embed.FS

const (
	preferredPort = 45781
	bindHost      = "127.0.0.1"
)

func init() {
	_ = mime.AddExtensionType(".js", "application/javascript; charset=utf-8")
	_ = mime.AddExtensionType(".mjs", "application/javascript; charset=utf-8")
	_ = mime.AddExtensionType(".css", "text/css; charset=utf-8")
	_ = mime.AddExtensionType(".svg", "image/svg+xml")
	_ = mime.AddExtensionType(".json", "application/json; charset=utf-8")
	_ = mime.AddExtensionType(".html", "text/html; charset=utf-8")
}

func findWindowsBrowser() string {
	if runtime.GOOS != "windows" {
		return ""
	}
	pf := os.Getenv("ProgramFiles")
	if pf == "" {
		pf = `C:\Program Files`
	}
	pf86 := os.Getenv("ProgramFiles(x86)")
	if pf86 == "" {
		pf86 = `C:\Program Files (x86)`
	}
	localAppData := os.Getenv("LOCALAPPDATA")
	if localAppData == "" {
		home, _ := os.UserHomeDir()
		localAppData = filepath.Join(home, "AppData", "Local")
	}

	candidates := []string{
		filepath.Join(pf86, "Microsoft", "Edge", "Application", "msedge.exe"),
		filepath.Join(pf, "Microsoft", "Edge", "Application", "msedge.exe"),
		filepath.Join(pf, "Google", "Chrome", "Application", "chrome.exe"),
		filepath.Join(pf86, "Google", "Chrome", "Application", "chrome.exe"),
		filepath.Join(localAppData, "Google", "Chrome", "Application", "chrome.exe"),
		filepath.Join(localAppData, "BraveSoftware", "Brave-Browser", "Application", "brave.exe"),
	}
	for _, p := range candidates {
		if st, err := os.Stat(p); err == nil && !st.IsDir() {
			return p
		}
	}
	return ""
}

func profileDataDir() string {
	base := os.Getenv("LOCALAPPDATA")
	if base == "" {
		home, _ := os.UserHomeDir()
		base = filepath.Join(home, "AppData", "Local")
	}
	dir := filepath.Join(base, "tick.sh", "desktop-profile")
	_ = os.MkdirAll(dir, 0o755)
	return dir
}

func listenLocal(headless bool) (net.Listener, int, error) {
	if !headless {
		if ln, err := net.Listen("tcp", fmt.Sprintf("%s:%d", bindHost, preferredPort)); err == nil {
			return ln, preferredPort, nil
		}
	}
	ln, err := net.Listen("tcp", fmt.Sprintf("%s:0", bindHost))
	if err != nil {
		return nil, 0, err
	}
	return ln, ln.Addr().(*net.TCPAddr).Port, nil
}

func main() {
	headlessTest := false
	for _, arg := range os.Args[1:] {
		if arg == "--headless-test" {
			headlessTest = true
		}
	}

	subFS, err := fs.Sub(embeddedWeb, "web")
	if err != nil {
		fmt.Fprintf(os.Stderr, "Failed to load bundled assets: %v\n", err)
		os.Exit(1)
	}

	var hasPing atomic.Bool
	var lastPingUnix atomic.Int64
	lastPingUnix.Store(time.Now().Unix())

	mux := http.NewServeMux()
	mux.HandleFunc("/__ping", func(w http.ResponseWriter, r *http.Request) {
		hasPing.Store(true)
		lastPingUnix.Store(time.Now().Unix())
		w.Header().Set("Cache-Control", "no-store")
		w.WriteHeader(http.StatusNoContent)
	})

	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		clean := path.Clean("/" + r.URL.Path)
		rel := strings.TrimPrefix(clean, "/")
		if rel == "" {
			rel = "index.html"
		}

		data, readErr := fs.ReadFile(subFS, rel)
		if readErr != nil {
			rel = "index.html"
			data, readErr = fs.ReadFile(subFS, rel)
			if readErr != nil {
				http.Error(w, "Not Found", http.StatusNotFound)
				return
			}
		}

		ext := strings.ToLower(path.Ext(rel))
		ct := mime.TypeByExtension(ext)
		if ct == "" {
			ct = "application/octet-stream"
		}
		w.Header().Set("Content-Type", ct)
		w.Header().Set("X-Content-Type-Options", "nosniff")
		if ext == ".html" {
			w.Header().Set("Cache-Control", "no-cache")
		} else {
			w.Header().Set("Cache-Control", "public, max-age=300")
		}
		w.WriteHeader(http.StatusOK)
		_, _ = w.Write(data)
	})

	ln, port, err := listenLocal(headlessTest)
	if err != nil {
		fmt.Fprintf(os.Stderr, "Failed to bind local server: %v\n", err)
		os.Exit(1)
	}

	appURL := fmt.Sprintf("http://localhost:%d", port)
	fmt.Printf("tick.sh desktop running at %s\n", appURL)

	srv := &http.Server{Handler: mux}
	go func() {
		_ = srv.Serve(ln)
	}()

	if headlessTest {
		select {}
	}

	var browserExited atomic.Bool

	if runtime.GOOS == "windows" {
		browserExe := findWindowsBrowser()
		if browserExe != "" {
			cmd := exec.Command(
				browserExe,
				"--app="+appURL,
				"--user-data-dir="+profileDataDir(),
				"--window-size=1140,780",
				"--no-first-run",
				"--no-default-browser-check",
			)
			if err := cmd.Start(); err == nil {
				go func() {
					_ = cmd.Wait()
					browserExited.Store(true)
					time.Sleep(2500 * time.Millisecond)
					if !hasPing.Load() || time.Now().Unix()-lastPingUnix.Load() > 5 {
						_ = srv.Close()
						os.Exit(0)
					}
				}()
			} else {
				_ = exec.Command("rundll32", "url.dll,FileProtocolHandler", appURL).Start()
				browserExited.Store(true)
			}
		} else {
			_ = exec.Command("rundll32", "url.dll,FileProtocolHandler", appURL).Start()
			browserExited.Store(true)
		}
	}

	// Clean watchdog shutdown once the window closes
	ticker := time.NewTicker(5 * time.Second)
	defer ticker.Stop()
	for range ticker.C {
		idle := time.Now().Unix() - lastPingUnix.Load()
		if hasPing.Load() && idle > 18 {
			_ = srv.Close()
			os.Exit(0)
		}
		if browserExited.Load() && !hasPing.Load() && idle > 30 {
			_ = srv.Close()
			os.Exit(0)
		}
	}
}
