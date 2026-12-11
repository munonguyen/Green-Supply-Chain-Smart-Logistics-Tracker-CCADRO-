#!/usr/bin/env python3
"""Replay one attributed OSRM response, never synthesize or service arbitrary route requests."""
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path

payload = Path(__file__).with_name('fixtures').joinpath('osrm-road.json').read_bytes()

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if not self.path.startswith('/route/v1/driving/106.750000,10.830000;106.820000,10.950000?'):
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def log_message(self, *_):
        pass

HTTPServer(('127.0.0.1', 18020), Handler).serve_forever()
