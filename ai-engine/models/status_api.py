"""Minimal stdlib HTTP status API exposing GET /models/status."""

from __future__ import annotations

import json
import os
from http.server import BaseHTTPRequestHandler, HTTPServer
from models.registry import ModelRegistry


def create_server(host: str = "127.0.0.1", port: int = 8090, registry_path: str | None = None) -> HTTPServer:
    registry = ModelRegistry(registry_path or os.getenv("MODEL_REGISTRY_PATH"))

    class Handler(BaseHTTPRequestHandler):
        def do_GET(self) -> None:
            if self.path != "/models/status":
                self.send_response(404)
                self.end_headers()
                return
            body = json.dumps({"models": [m.to_dict() for m in registry.status_all()]}).encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def log_message(self, format: str, *args) -> None:
            return

    return HTTPServer((host, port), Handler)


if __name__ == "__main__":
    srv = create_server()
    print("Model Status API listening on http://127.0.0.1:8090/models/status")
    srv.serve_forever()
