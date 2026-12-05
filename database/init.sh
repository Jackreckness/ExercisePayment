#!/bin/sh
# Postgres runs this once, the first time it starts on an empty data directory.
# It creates each database, then each table inside the database its folder is named after.
set -e

for script in /database/databases/*.sql; do
    psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d postgres -f "$script"
done

for folder in /database/tables/*/; do
    for script in "$folder"*.sql; do
        psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$(basename "$folder")" -f "$script"
    done
done
