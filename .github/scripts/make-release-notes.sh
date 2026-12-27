#!/usr/bin/env bash
# Generates the GitHub release body (Markdown) for the current tag.
# Usage: make-release-notes.sh <tag> <default-branch> <repo "owner/name"> <output file>
set -euo pipefail

TAG="$1"
DEFAULT_BRANCH="$2"
REPO="$3"
OUT="$4"
JAR="ArchaicFix-${TAG}.jar"

# Previous release tag (any tag except the current one), used as the changelog start.
PREV=$(git describe --tags --abbrev=0 --match 'v*' "${TAG}^" 2>/dev/null || true)
if [ -n "$PREV" ]; then
  RANGE="${PREV}..HEAD"
else
  # First release: changes are the commits that are not in the default branch yet.
  # Tag-triggered checkouts don't fetch branches, so fetch the default branch explicitly.
  if ! git rev-parse -q --verify "refs/remotes/origin/${DEFAULT_BRANCH}" >/dev/null; then
    git fetch --no-tags -q origin "${DEFAULT_BRANCH}:refs/remotes/origin/${DEFAULT_BRANCH}" || true
  fi
  RANGE="origin/${DEFAULT_BRANCH}..HEAD"
fi

{
  echo "## Внесённые изменения"
  echo
  echo "| # | Описание изменения | Коммит |"
  echo "|---|---|---|"
  i=0
  # Tab-separated: full hash, subject. --no-merges keeps the list readable.
  while IFS=$'\t' read -r hash subject; do
    [ -z "$hash" ] && continue
    i=$((i + 1))
    short="${hash:0:7}"
    # Escape pipes so they don't break the table.
    subject="${subject//|/\\|}"
    echo "| ${i} | ${subject} | [${short}](https://github.com/${REPO}/commit/${hash}) |"
  done < <(git log --no-merges --format=$'%H\t%s' "$RANGE" 2>/dev/null || true)
  if [ "$i" -eq 0 ]; then
    echo "| – | Без изменений относительно предыдущего релиза | – |"
  fi
  echo
  echo "## Установка"
  echo
  echo "1. Скачайте файл \`${JAR}\` из раздела Assets этого релиза."
  echo "2. Поместите его в папку \`mods\` вашего клиента Minecraft 1.7.10."
  echo "3. Установите обязательные зависимости: [GTNHMixins](https://github.com/GTNewHorizons/GTNHMixins) >= 2.0.0 и [UniMixins](https://github.com/LegacyModdingMC/UniMixins) >= 0.1.16."
} > "$OUT"
