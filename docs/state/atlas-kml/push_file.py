#!/usr/bin/env python3
"""Push one file to a GitHub branch via the github MCP CLI (create_or_update_file).

Usage: push_file.py <repo-path> <current-blob-sha> <branch> <commit-message> <local-file>
Content is sent as plain text; the server base64-encodes it.
"""
import json
import subprocess
import sys

path, sha, branch, message, local = sys.argv[1:6]
with open(local, encoding="utf-8") as f:
    content = f.read()
args = {
    "owner": "GhostMan612",
    "repo": "Sovereign-Atlas-Engine",
    "path": path,
    "content": content,
    "message": message,
    "branch": branch,
    "sha": sha,
}
result = subprocess.run(
    ["/opt/hatch/bin/github", "call-tool", "--name", "create_or_update_file",
     "--arguments-json", json.dumps(args)],
    capture_output=True, text=True, timeout=900,
)
print(result.stdout)
print(result.stderr, file=sys.stderr)
sys.exit(result.returncode)
