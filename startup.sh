#!/usr/bin/env bash
set -euo pipefail

project_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
has_input=false
for arg in "$@"; do
    if [[ "$arg" == --project=* || "$arg" != --* ]]; then
        has_input=true
        break
    fi
done

if [[ "$has_input" == false ]]; then
    set -- "$project_dir/modules/core/build/classes/kotlin/main" \
        "$project_dir/modules/webui/build/classes/kotlin/main" "$@"
fi

"$project_dir/gradlew" -p "$project_dir" :webui:installDist
exec "$project_dir/modules/webui/build/install/webui/bin/webui" "$@"
