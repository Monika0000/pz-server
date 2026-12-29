#!/bin/bash
# Команды консоли приходят через канал: у службы нет терминала.
set -e
pipe=/run/pzserver/console
rm -f "$pipe"
mkfifo -m 600 "$pipe"
exec 3<>"$pipe"
exec /usr/games/pzserver/server/start-server.sh -cachedir=/usr/games/pzserver/data -servername monika <&3
