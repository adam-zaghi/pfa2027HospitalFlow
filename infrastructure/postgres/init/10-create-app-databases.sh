#!/usr/bin/env bash
set -Eeuo pipefail

create_app_database() {
  local app_database="$1"
  local app_user="$2"
  local app_password="$3"

  for identifier in "$app_database" "$app_user"; do
    if [[ ! "$identifier" =~ ^[a-z][a-z0-9_]*$ ]]; then
      printf 'Invalid PostgreSQL identifier: %s\n' "$identifier" >&2
      return 1
    fi
  done

  if [[ "$app_user" == "$POSTGRES_USER" || "$app_database" == "$POSTGRES_DB" ]]; then
    printf 'Application database and role must differ from the PostgreSQL administrator.\n' >&2
    return 1
  fi

  psql \
    --username "$POSTGRES_USER" \
    --dbname "$POSTGRES_DB" \
    --set ON_ERROR_STOP=1 \
    --set app_user="$app_user" \
    --set app_password="$app_password" \
    --set app_database="$app_database" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'app_user', :'app_password') \gexec
SELECT format('CREATE DATABASE %I OWNER %I', :'app_database', current_user) \gexec
SELECT format('REVOKE ALL ON DATABASE %I FROM PUBLIC', :'app_database') \gexec
SELECT format('GRANT CONNECT ON DATABASE %I TO %I', :'app_database', :'app_user') \gexec
SQL

  psql \
    --username "$POSTGRES_USER" \
    --dbname "$app_database" \
    --set ON_ERROR_STOP=1 \
    --set app_user="$app_user" <<'SQL'
REVOKE ALL ON SCHEMA public FROM PUBLIC;
CREATE SCHEMA app AUTHORIZATION :"app_user";
SELECT format(
  'ALTER ROLE %I IN DATABASE %I SET search_path TO app',
  :'app_user',
  current_database()
) \gexec
SQL
}

psql \
  --username "$POSTGRES_USER" \
  --dbname "$POSTGRES_DB" \
  --set ON_ERROR_STOP=1 <<'SQL'
REVOKE CONNECT ON DATABASE postgres FROM PUBLIC;
REVOKE CONNECT ON DATABASE template1 FROM PUBLIC;
SQL

create_app_database "$POSTGRES_AUTH_DB" "$POSTGRES_AUTH_USER" "$POSTGRES_AUTH_PASSWORD"
create_app_database "$POSTGRES_REFERENCE_DB" "$POSTGRES_REFERENCE_USER" "$POSTGRES_REFERENCE_PASSWORD"
create_app_database "$POSTGRES_QUALITY_DB" "$POSTGRES_QUALITY_USER" "$POSTGRES_QUALITY_PASSWORD"
create_app_database "$POSTGRES_ACTIVITY_DB" "$POSTGRES_ACTIVITY_USER" "$POSTGRES_ACTIVITY_PASSWORD"
create_app_database "$POSTGRES_ALERT_DB" "$POSTGRES_ALERT_USER" "$POSTGRES_ALERT_PASSWORD"
