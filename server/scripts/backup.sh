#!/bin/zsh
# Резервная копия базы ТехноСклада (ТЗ 5.6.4): pg_dump схемы project в папку backups/.
# Запускается ежедневно через launchd (scripts/ru.tehnosklad.backup.plist), хранятся 30 последних копий.
#
# Восстановление из копии (схема project пересоздаётся):
#   /opt/homebrew/opt/libpq/bin/pg_restore --clean --if-exists \
#     -d "host=edu-pg.itiscaf.ru port=5432 dbname=db_m_m_nematzhanov user=$DB_USER" backups/<файл>.dump
cd "$(dirname "$0")/.."
set -a; . ./.env.local; set +a
PG_DUMP=/opt/homebrew/opt/libpq/bin/pg_dump   # версия не ниже, чем у сервера базы (18)
KEEP=30

mkdir -p backups && chmod 700 backups
FILE="backups/tehnosklad_$(date +%Y-%m-%d_%H%M).dump"
LOG=backups/backup.log

# предупреждения pg_dump о «петлях зависимостей» у индексов безвредны (копия восстанавливается полностью),
# поэтому вывод pg_dump попадает в журнал только при ошибке
ERR=$(mktemp)
if PGPASSWORD="$DB_PASSWORD" "$PG_DUMP" -Fc -n project -f "$FILE.part" \
        "host=edu-pg.itiscaf.ru port=5432 dbname=db_m_m_nematzhanov user=$DB_USER connect_timeout=20" 2> "$ERR"; then
    mv "$FILE.part" "$FILE" && chmod 600 "$FILE"
    echo "$(date '+%Y-%m-%d %H:%M:%S') ок      $FILE $(du -h "$FILE" | cut -f1)" >> "$LOG"
else
    rm -f "$FILE.part"
    { echo "$(date '+%Y-%m-%d %H:%M:%S') ОШИБКА  копия не сделана"; cat "$ERR"; } >> "$LOG"
    rm -f "$ERR"
    exit 1
fi
rm -f "$ERR"

# старые копии удаляются, остаются KEEP последних
ls -1t backups/tehnosklad_*.dump | tail -n +$((KEEP + 1)) | while read -r old; do rm -f "$old"; done
