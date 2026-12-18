#!/bin/zsh
# Проверка безопасности сервера и уборка за ней: тестовые продажи и записи журнала о товарах QA-… удаляются из базы,
# курсы валют возвращаются к значениям до теста.
cd "$(dirname "$0")/.."
set -a; . ./.env.local; set +a
Q(){ PGOPTIONS='-c search_path=project' PGPASSWORD="$DB_PASSWORD" psql -q "host=edu-pg.itiscaf.ru port=5432 dbname=db_m_m_nematzhanov user=$DB_USER" -c "$1"; }
Q "UPDATE app_users SET failed_attempts = 0, locked_until = NULL"
RATES=$(PGOPTIONS='-c search_path=project' PGPASSWORD="$DB_PASSWORD" psql -At "host=edu-pg.itiscaf.ru port=5432 dbname=db_m_m_nematzhanov user=$DB_USER" \
  -c "SELECT format('UPDATE currencies SET rate_rub = %s, updated_on = %L WHERE code = %L;', rate_rub, updated_on, code) FROM currencies")
python3 scripts/security_test.py "$@"
Q "$RATES"
Q "DELETE FROM sales WHERE article LIKE 'QA-%'"
Q "DELETE FROM stock_operations WHERE article LIKE 'QA-%'"
Q "UPDATE app_users SET failed_attempts = 0, locked_until = NULL"
