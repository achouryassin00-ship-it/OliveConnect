"""Run the connected local demo. Ctrl+C stops both children and preserves the database."""
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import sys
import time
from urllib.request import urlopen

root = Path(__file__).resolve().parents[2]
frontend = root / "frontend"
jar = root / "backend/target/oliveconnect-backend-0.1.0-SNAPSHOT.jar"
vite = frontend / "node_modules/vite/bin/vite.js"
java_home = os.environ.get("JAVA_HOME")
java = str(Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java")) if java_home else shutil.which("java")
node = shutil.which("node")

def main():
    if not java or not node or not jar.is_file() or not vite.is_file():
        raise SystemExit("Préparer le JDK 21+, npm ci et le jar Maven selon docs/TESTING_GUIDE.md.")
    for port in (5176, 8086):
        with socket.socket() as probe:
            if probe.connect_ex(("127.0.0.1", port)) == 0:
                raise SystemExit(f"Port {port} occupé. Vérifier la démo déjà lancée.")
    with socket.create_connection(("127.0.0.1", 27017), timeout=3):
        pass
    database = sys.argv[1] if len(sys.argv) == 2 else "oliveconnect_demo_j10"
    if not database.startswith("oliveconnect_demo_") or not database.replace("_","").isalnum():
        raise SystemExit("Choisir un nom local de la forme oliveconnect_demo_exemple.")
    backend_env = dict(os.environ, SERVER_PORT="8086", SERVER_ADDRESS="127.0.0.1",
        SPRING_PROFILES_ACTIVE="dev", SPRING_DATA_MONGODB_DATABASE=database,
        MONGODB_URI="mongodb://127.0.0.1:27017/"+database, JWT_SECRET=secrets.token_hex(32),
        SEED_ENABLED="true", SEED_DEFAULT_PASSWORD="OliveDemo10!", CORS_ALLOWED_ORIGINS="http://127.0.0.1:5176")
    front_env = dict(os.environ, VITE_API_ENABLED="true", VITE_API_BASE_URL="/api",
                     API_PROXY_TARGET="http://127.0.0.1:8086")
    children = []
    try:
        backend = subprocess.Popen([java, "-jar", str(jar)], cwd=root/"backend", env=backend_env)
        children.append(backend)
        for _ in range(60):
            if backend.poll() is not None:
                raise SystemExit("Spring Boot arrêté. Vérifier le JDK et le journal ci-dessus.")
            try:
                with urlopen("http://127.0.0.1:8086/api/health",timeout=2) as response:
                    if response.status == 200:
                        break
            except OSError:
                time.sleep(1)
        else:
            raise SystemExit("Le contrôle de santé Spring Boot/MongoDB a expiré.")
        children.append(subprocess.Popen([node,str(vite),"--host","127.0.0.1","--port","5176","--strictPort"],
                                         cwd=frontend,env=front_env))
        print(f"OliveConnect · http://127.0.0.1:5176/connexion · MongoDB {database}",flush=True)
        while all(child.poll() is None for child in children):
            time.sleep(1)
        raise SystemExit("Un service de la démonstration s’est arrêté.")
    finally:
        for child in reversed(children):
            if child.poll() is None:
                child.terminate()
                try:
                    child.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    child.kill()
                    child.wait()

if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        pass
    except OSError as exc:
        raise SystemExit(f"Démarrage impossible. Vérifier MongoDB et les exécutables. {exc}")
