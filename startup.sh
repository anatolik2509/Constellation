#!/usr/bin/env bash
set -euo pipefail

project_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
"$project_dir/gradlew" -p "$project_dir" :cli:installDist
has_input=false
for arg in "$@"; do
    if [[ "$arg" == --project=* || "$arg" != -* ]]; then
        has_input=true
        break
    fi
done
if [[ "$has_input" == false ]]; then
    set -- "--project=$project_dir" "$@"
fi
exec "$project_dir/modules/cli/build/install/constellation/bin/constellation" "$@"
