-- psql -XqAt -v ON_ERROR_STOP=1. Stop submissions and drain Redis first.
BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
SET LOCAL TIME ZONE 'UTC';
SET LOCAL bytea_output = 'hex';
SELECT json_build_object('clients', (SELECT count(*) FROM clients),
                         'submissions', (SELECT count(*) FROM submissions));
SELECT row_to_json(c) FROM clients c ORDER BY id;
SELECT row_to_json(s) FROM submissions s ORDER BY id;
COMMIT;
