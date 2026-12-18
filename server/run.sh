#!/bin/zsh
# Запуск сервера: доступ к БД берётся из .env.local (файл не попадает в git).
# Сервер объявляет себя в локальной сети через Bonjour (_tehnosklad._tcp), приложение находит его само —
# IP-адрес Mac можно не знать и не вписывать.
cd "$(dirname "$0")"
set -a; . ./.env.local; set +a
PORT=${PORT:-8443}
dns-sd -R "TehnoSklad" _tehnosklad._tcp local "$PORT" path=/api > /dev/null 2>&1 &
BONJOUR=$!
trap 'kill $BONJOUR 2>/dev/null' EXIT INT TERM
"/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" -jar target/tehnosklad-server-0.1.0.jar
