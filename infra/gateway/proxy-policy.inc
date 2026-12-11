proxy_pass http://gateway_pool;
proxy_http_version 1.1;
proxy_set_header Host $host;
proxy_set_header X-Verified-Client-IP $remote_addr;
proxy_set_header X-Verified-Proto $scheme;
proxy_set_header Forwarded '';
proxy_set_header X-Forwarded-For '';
proxy_set_header X-Forwarded-Host '';
proxy_set_header X-Forwarded-Proto '';
proxy_set_header X-Real-IP '';
proxy_set_header X-Internal-Token '';
proxy_set_header Upgrade $http_upgrade;
proxy_set_header Connection $connection_upgrade;
proxy_connect_timeout 2s;
proxy_read_timeout 90s;
proxy_send_timeout 30s;
proxy_buffering off;
# Buffer bounded request bodies at the edge, including chunked bodies, before forwarding.
proxy_request_buffering on;
proxy_next_upstream error timeout;
proxy_next_upstream_tries 2;
# Deliberately omit non_idempotent: nginx must not replay a sent mutation.
