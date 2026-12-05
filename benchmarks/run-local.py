"""Start a temporary localhost EventFlow process and collect Node workload output."""

import argparse
import os
import platform
import re
import subprocess
import time
from pathlib import Path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", default="java")
    parser.add_argument("--jar", default="target/eventflow-0.0.1-SNAPSHOT.jar")
    parser.add_argument("--output", default="target/benchmark-results.jsonl")
    parser.add_argument("clients", type=int, nargs="*", default=[100, 500, 1000])
    args = parser.parse_args()

    root = Path(__file__).resolve().parent.parent
    jar = (root / args.jar).resolve(strict=True)
    target = root / "target"
    target.mkdir(exist_ok=True)
    log = target / "benchmark-server.log"
    results = root / args.output
    print(platform.platform(), f"logical CPUs: {os.cpu_count()}", flush=True)
    command = [
        args.java, "-Xms256m", "-Xmx1024m", "-Duser.timezone=UTC", "-jar", str(jar),
        "--spring.profiles.active=benchmark", "--server.address=127.0.0.1", "--server.port=0",
        "--logging.level.com.eventflow.config.AsyncConfig=WARN",
    ]

    with log.open("w", encoding="utf-8") as server_output:
        server = subprocess.Popen(command, cwd=root, stdin=subprocess.DEVNULL,
                                  stdout=server_output, stderr=subprocess.STDOUT)
        try:
            port = wait_for_port(server, log)
            environment = dict(os.environ, EVENTFLOW_URL=f"http://127.0.0.1:{port}")
            with results.open("w", encoding="utf-8") as output:
                runner = subprocess.Popen(["node", "benchmarks/load.mjs", *map(str, args.clients)],
                                          cwd=root, env=environment, stdout=subprocess.PIPE, text=True)
                try:
                    for line in runner.stdout:
                        output.write(line)
                        output.flush()
                        print(line, end="", flush=True)
                    if runner.wait(timeout=10):
                        raise RuntimeError("Benchmark did not complete")
                finally:
                    if runner.poll() is None:
                        runner.terminate()
        finally:
            if server.poll() is None:
                server.terminate()
            server.wait(timeout=15)


def wait_for_port(process, log):
    deadline = time.monotonic() + 180
    while time.monotonic() < deadline and process.poll() is None:
        output = log.read_text(encoding="utf-8", errors="replace")
        ready = re.search(r"Tomcat started on port (\d+)", output)
        if ready:
            return int(ready[1])
        time.sleep(0.5)
    raise RuntimeError(f"Benchmark server failed to start. See {log}")


if __name__ == "__main__":
    main()
