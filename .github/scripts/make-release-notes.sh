#!/usr/bin/env bash
# Generates the GitHub release body (Markdown) for the current tag.
# Usage: make-release-notes.sh <tag> <baseline-ref> <repo "owner/name"> <output file>
# baseline-ref is used only when there is no previous release tag.
# Changelog: .github/release-notes/<tag>.md (Russian, hand-written) if present, otherwise generated from commits.
# Requires GH_TOKEN for the GitHub API (falls back to local git history if unavailable).
set -euo pipefail

TAG="$1"
BASELINE="$2"
REPO="$3"
OUT="$4"
JAR="ArchaicFix-${TAG}.jar"

# Changelog start: previous release tag if one exists, otherwise the baseline ref

PREV=$(git describe --tags --abbrev=0 --match 'v*' "${TAG}^" 2>/dev/null || true)
BASE="${PREV:-$BASELINE}"

# Tab-separated "full-sha<TAB>subject" for non-merge commits in BASE...TAG.
COMMITS=""
if [ -n "${GH_TOKEN:-}" ]; then
  COMMITS=$(gh api "repos/${REPO}/compare/${BASE}...${TAG}" --paginate \
    --jq '.commits[] | select((.parents | length) < 2) | [.sha, (.commit.message | split("\n")[0])] | @tsv' 2>/dev/null || true)
fi
if [ -z "$COMMITS" ]; then
  if ! git rev-parse -q --verify "refs/remotes/origin/${BASE}" >/dev/null; then
    git fetch --no-tags -q origin "${BASE}:refs/remotes/origin/${BASE}" || true
  fi
  COMMITS=$(git log --no-merges --format=$'%H\t%s' "origin/${BASE}..HEAD" 2>/dev/null || true)
fi

NOTES_FILE="$(dirname "$0")/../release-notes/${TAG}.md"
{
  echo "## Внесённые изменения"
  echo
  if [ -f "$NOTES_FILE" ]; then
    # Hand-written Russian changelog for this tag takes precedence over generated commit subjects.
    cat "$NOTES_FILE"
  else
    echo "| # | Описание изменения | Коммит |"
    echo "|---|---|---|"
    i=0
    while IFS=$'\t' read -r hash subject; do
      [ -z "$hash" ] && continue
      i=$((i + 1))
      # Escape pipes so they don't break the table.
      subject="${subject//|/\\|}"
      echo "| ${i} | ${subject} | [${hash:0:7}](https://github.com/${REPO}/commit/${hash}) |"
    done <<< "$COMMITS"
    if [ "$i" -eq 0 ]; then
      echo "| – | Без изменений относительно предыдущего релиза | – |"
    fi
  fi
  echo
  echo "## Установка"
  echo
  echo "1. Скачайте файл \`${JAR}\` из раздела Assets этого релиза."
  echo "2. Поместите его в папку \`mods\` вашего клиента Minecraft 1.7.10."
  echo "3. Установите обязательные зависимости: [GTNHMixins](https://github.com/GTNewHorizons/GTNHMixins) >= 2.0.0 и [UniMixins](https://github.com/LegacyModdingMC/UniMixins) >= 0.1.16."
} > "$OUT"
