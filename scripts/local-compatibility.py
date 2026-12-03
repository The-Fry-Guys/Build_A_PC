#!/usr/bin/env python3
"""Import an offline catalog export into this project's Compose database only."""

import argparse
import csv
import http.client
import io
import os
from pathlib import Path
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid


ROOT = Path(__file__).resolve().parents[1]
DETAILS = {
    "case_accessory", "case", "case_fan", "cpu_cooler", "cpu",
    "external_hard_drive", "fan_controller", "headphones", "internal_hard_drive",
    "keyboard", "memory", "monitor", "motherboard", "mouse", "optical_drive",
    "os", "power_supply", "sound_card", "speakers", "thermal_paste", "ups",
    "video_card", "webcam", "wired_network_card", "wireless_network_card",
}
TABLES = {"catalog_parts"} | {f"{name}_details" for name in DETAILS}
CSV_TABLES = {
    f"{name}_details" for name in (
        "case", "case_fan", "cpu_cooler", "cpu", "memory", "motherboard",
        "power_supply", "video_card",
    )
} | {"catalog_part_provenance"}
COMPOSE = ["docker", "compose", "--profile", "local"]
COPY_HEADER = re.compile(r'COPY "public"\."([a-z_]+)" \((.*?)\) FROM stdin;\n?$')


def compose_env():
    # Override any remote database/API defaults for this child process only.
    return dict(os.environ, COMPOSE_DB_URL="jdbc:postgresql://db:5432/buildapc",
                EXPO_PUBLIC_API_URL="http://localhost:8080/api/v1")


def compose(*args, **kwargs):
    return subprocess.run(COMPOSE + list(args), cwd=ROOT, env=compose_env(),
                          check=True, **kwargs)


def psql(sql):
    # The destination is always the db service, never a DB_URL from an env file.
    return compose(
        "exec", "-T", "db", "sh", "-c",
        'exec psql -X -q -A -t -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"',
        input=sql, text=True, stdout=subprocess.PIPE,
    ).stdout


def read_dump(path):
    blocks = {}
    active = None
    with path.open(encoding="utf-8", newline="") as source:
        for line in source:
            if active:
                if line.rstrip("\r\n") == r"\.":
                    active = None
                else:
                    blocks[active][1].append(line)
            elif line.startswith("COPY "):
                match = COPY_HEADER.fullmatch(line)
                if not match or match[1] not in TABLES:
                    raise ValueError("Export contains an unexpected COPY table/header.")
                active = match[1]
                if active in blocks:
                    raise ValueError(f"Repeated export table: {active}")
                columns = match[2].replace('"', '').split(", ")
                if not all(re.fullmatch(r"[a-z_][a-z0-9_]*", col) for col in columns):
                    raise ValueError(f"Invalid column names: {active}")
                blocks[active] = (columns, [])
    if active or "catalog_parts" not in blocks or not blocks["catalog_parts"][1]:
        raise ValueError("Export is incomplete or has no catalog records.")
    # Deliberately use only COPY data, not SQL statements from the supplied dump.
    return blocks


def validate_ids(blocks, csv_dir):
    categories = {}
    for table, (columns, rows) in blocks.items():
        key = "id" if table == "catalog_parts" else "part_id"
        if key not in columns:
            raise ValueError(f"Missing {key} in {table}")
        seen = set()
        for row in rows:
            fields = row.rstrip("\r\n").split("\t")
            if len(fields) != len(columns):
                raise ValueError(f"Unexpected field count in {table}")
            part_id = fields[columns.index(key)]
            uuid.UUID(part_id)
            if part_id in seen:
                raise ValueError(f"Duplicate ID in {table}: {part_id}")
            seen.add(part_id)
            if table == "catalog_parts":
                categories[part_id] = fields[columns.index("category")]
    for table, (columns, rows) in blocks.items():
        if table == "catalog_parts":
            continue
        expected = table.removesuffix("_details").replace("_", "-")
        for row in rows:
            part_id = row.rstrip("\r\n").split("\t")[columns.index("part_id")]
            if categories.get(part_id) != expected:
                raise ValueError(f"Missing catalog ID or category mismatch in {table}: {part_id}")

    files = {p.stem: p for p in csv_dir.glob("*.csv")}
    if set(files) != CSV_TABLES:
        raise ValueError(f"Expected nine specification CSVs; found: {sorted(files)}")
    overlays = {}
    for table, path in sorted(files.items()):
        with path.open(encoding="utf-8-sig", newline="") as source:
            reader = csv.DictReader(source)
            columns = reader.fieldnames
            if not columns or "part_id" not in columns or len(set(columns)) != len(columns):
                raise ValueError(f"Invalid CSV header in {path.name}")
            if not all(re.fullmatch(r"[a-z_][a-z0-9_]*", col) for col in columns):
                raise ValueError(f"Invalid column names in {path.name}")
            rows = list(reader)
        seen = set()
        for row in rows:
            if None in row or any(value is None for value in row.values()):
                raise ValueError(f"Wrong field count in {path.name}")
            part_id = row["part_id"]
            uuid.UUID(part_id)
            if part_id not in categories or part_id in seen:
                raise ValueError(f"Unknown or duplicate ID in {path.name}: {part_id}")
            seen.add(part_id)
            if table != "catalog_part_provenance":
                expected = table.removesuffix("_details").replace("_", "-")
                if categories[part_id] != expected:
                    raise ValueError(f"Category mismatch in {path.name}: {part_id}")
        overlays[table] = (columns, rows)
    return overlays


def stage(table, columns, data, csv_format=False):
    target = "catalog_parts" if table == "catalog_part_provenance" else table
    columns = ["id" if col == "part_id" and target == "catalog_parts" else col for col in columns]
    key = "id" if target == "catalog_parts" else "part_id"
    names = ", ".join(f'"{col}"' for col in columns)
    updates = ", ".join(f'"{col}" = EXCLUDED."{col}"' for col in columns if col != key)
    temp = f"import_{table}"
    format_clause = " WITH (FORMAT csv, NULL '')" if csv_format else ""
    if table == "catalog_part_provenance":
        # This CSV has no name/category, so use a typed projection without the
        # required catalog columns and update only already-imported records.
        create = f'CREATE TEMP TABLE {temp} ON COMMIT DROP AS SELECT {names} FROM public.catalog_parts WITH NO DATA;'
        assignments = ", ".join(f'"{col}" = s."{col}"' for col in columns if col != key)
        merge = f'UPDATE public.catalog_parts p SET {assignments} FROM {temp} s WHERE p.id = s.id;'
    else:
        create = f'CREATE TEMP TABLE {temp} (LIKE public."{target}") ON COMMIT DROP;'
        merge = (f'INSERT INTO public."{target}" ({names}) SELECT {names} FROM {temp} '
                 f'ON CONFLICT ("{key}") DO UPDATE SET {updates};')
    return f"{create}\nCOPY {temp} ({names}) FROM stdin{format_clause};\n{data}\\.\n{merge}\nDROP TABLE {temp};\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dump", type=Path, default=ROOT / ".temp/supabase-export/catalog-data.sql")
    parser.add_argument("--csv-dir", type=Path, default=ROOT / ".temp/compatibility_import_csvs(3)")
    parser.add_argument("--validate-only", action="store_true", help="Validate files without starting Docker or importing")
    parser.add_argument("--start", action="store_true", help="Also build/start the local API and web client")
    args = parser.parse_args()
    blocks = read_dump(args.dump)
    overlays = validate_ids(blocks, args.csv_dir)
    print(f"Validated {len(blocks['catalog_parts'][1]):,} parts, {len(blocks)-1} detail tables, and nine CSVs.", flush=True)
    if args.validate_only:
        return
    compose("up", "-d", "--wait", "db")
    schema = set(psql("SELECT table_name || '.' || column_name FROM information_schema.columns WHERE table_schema = 'public';").splitlines())
    for table, (columns, _) in list(blocks.items()) + list(overlays.items()):
        target = "catalog_parts" if table == "catalog_part_provenance" else table
        for col in columns:
            col = "id" if table == "catalog_part_provenance" and col == "part_id" else col
            if f"{target}.{col}" not in schema:
                raise ValueError(f"Local schema is missing {target}.{col}; update the local schema before importing.")
    sql = ["BEGIN;", "SELECT pg_advisory_xact_lock(43866778);"]
    for table in ["catalog_parts"] + sorted(TABLES - {"catalog_parts"}):
        if table in blocks:
            columns, rows = blocks[table]
            sql.append(stage(table, columns, "".join(rows)))
    for table, (columns, rows) in overlays.items():
        output = io.StringIO(newline="")
        writer = csv.writer(output, lineterminator="\n")
        writer.writerows([row[col] for col in columns] for row in rows)
        sql.append(stage(table, columns, output.getvalue(), csv_format=True))
    sql.append("COMMIT;")
    psql("\n".join(sql))
    print("Import committed to the local Compose database. Existing users and builds were preserved.", flush=True)
    for table, (_, rows) in overlays.items():
        print(f"  {table}: {len(rows):,} rows")
    print("Local catalog total:", psql("SELECT count(*) FROM public.catalog_parts;").strip())
    if args.start:
        compose("up", "--build", "-d", "api", "expo")
        for _ in range(90):
            try:
                with urllib.request.urlopen("http://localhost:8080/actuator/health", timeout=2) as response:
                    if response.status == 200:
                        print("API ready: http://localhost:8080\nWeb client: http://localhost:8081")
                        break
            except (urllib.error.URLError, TimeoutError, ConnectionError, http.client.HTTPException):
                pass
            time.sleep(2)
        else:
            raise RuntimeError("Local API did not become healthy; inspect docker compose logs api.")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, RuntimeError, subprocess.CalledProcessError) as error:
        print(f"Local compatibility setup failed: {error}", file=sys.stderr)
        sys.exit(1)
