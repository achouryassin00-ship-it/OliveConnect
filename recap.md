Browser
  │
  ▼  (ports 80 / 443, HTTPS)
[1] Host Nginx on Ubuntu  ──► uses olveconnect.cloud.conf
  │   • Holds Let's Encrypt SSL certs
  │   • Rejects unknown domains/direct IP (444)
  │   • Forwards traffic to 127.0.0.1:8181
  ▼
[2] Docker Nginx inside oliveovh-frontend-1  ──► uses oliveconnect.conf
      • Holds the compiled React files (/usr/share/nginx/html)
      • Handles React SPA routing (try_files ... /index.html)
      • Proxies /api/ to http://backend:8080 inside the private Docker network


127.0.0.1:8181 is the Docker port mapping for your oliveovh-frontend-1 container (127.0.0.1:8181 -> container port 80), set in docker-compose.yml and ~/oliveconnect/.env (FRONTEND_BIND=127.0.0.1, FRONTEND_PORT=8181).

What lives behind 127.0.0.1:8181:


  

  
React frontend (built static files inside oliveovh-frontend-1) on /

  
Spring Boot API (proxied internally from oliveovh-frontend-1 to oliveovh-backend-1:8080) on /api/