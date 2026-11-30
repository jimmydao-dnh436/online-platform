import json
import os
from pathlib import Path
from collections import defaultdict, deque

import psycopg
from dotenv import load_dotenv

ROOT = Path(__file__).resolve().parent
DATA_DIR = ROOT / "data"

load_dotenv(ROOT / ".env")

DB_URL = os.getenv("DB_URL")
DB_USER = os.getenv("DB_USER")
DB_PASSWORD = os.getenv("DB_PASSWORD")

EXCLUDED_TABLES = {
    table.strip()
    for table in os.getenv(
        "EXCLUDED_TABLES", "flyway_schema_history"
    ).split(",")
    if table.strip()
}


def get_tables(connection):
    rows = connection.execute("""
        SELECT tablename
        FROM pg_tables
        WHERE schemaname = 'public'
        ORDER BY tablename;
    """).fetchall()

    return {
        row[0] for row in rows
        if row[0] not in EXCLUDED_TABLES
    }


def get_dependencies(connection):
    rows = connection.execute("""
        SELECT DISTINCT
            child.relname AS dependent_table,
            parent.relname AS referenced_table
        FROM pg_constraint c
        JOIN pg_class child
            ON child.oid = c.conrelid
        JOIN pg_namespace child_ns
            ON child_ns.oid = child.relnamespace
        JOIN pg_class parent
            ON parent.oid = c.confrelid
        JOIN pg_namespace parent_ns
            ON parent_ns.oid = parent.relnamespace
        WHERE c.contype = 'f'
          AND child_ns.nspname = 'public'
          AND parent_ns.nspname = 'public';
    """).fetchall()

    return [(dependent, referenced) for dependent, referenced in rows]


def topological_sort(tables, dependencies):
    graph = defaultdict(list)
    in_degree = {table: 0 for table in tables}

    for dependent, referenced in dependencies:
        if dependent == referenced:
            continue
        #self-reference is deliberately skipped because the entity itself might have been a tree.
        
        if dependent not in tables or referenced not in tables:
            continue

        graph[referenced].append(dependent)
        in_degree[dependent] += 1

    queue = deque(sorted(
        table for table, degree in in_degree.items() if degree == 0
    ))

    order = []

    while queue:
        table = queue.popleft()
        order.append(table)

        for dependent in sorted(graph[table]):
            in_degree[dependent] -= 1

            if in_degree[dependent] == 0:
                queue.append(dependent)

    if len(order) != len(tables):
        remaining = sorted(tables - set(order))
        raise ValueError(
            f"Circular dependencies detected: {', '.join(remaining)}"
        )

    return order


def insert_file(connection, table):
    file = DATA_DIR / f"{table}.json"

    if not file.exists():
        file.write_text("[]\n", encoding="utf-8")
        print(f"Created empty {file.name}; skipping")
        return

    with file.open(encoding="utf-8") as f:
        records = json.load(f)

    if not isinstance(records, list):
        raise ValueError(f"{file.name} must contain a JSON array")

    for record in records:
        if not isinstance(record, dict) or not record:
            raise ValueError(f"Invalid record in {file.name}")

        columns = list(record.keys())

        if not all(
            column.replace("_", "").isalnum()
            for column in columns
        ):
            raise ValueError(f"Invalid column name in {file.name}")

        column_list = ", ".join(f'"{column}"' for column in columns)
        placeholders = ", ".join(["%s"] * len(columns))

        sql = (
            f'INSERT INTO public."{table}" ({column_list}) '
            f"VALUES ({placeholders}) ON CONFLICT DO NOTHING"
        )

        connection.execute(sql, [record[column] for column in columns])

    print(f"{table}: {len(records)} records processed")


def main():
    if not all([DB_URL, DB_USER, DB_PASSWORD]):
        raise ValueError("Missing database configuration in devdata/.env")

    assert DB_URL

    if not DB_URL.startswith("jdbc:postgresql://"):
        raise ValueError("Invalid PostgreSQL DB_URL")

    with psycopg.connect(
        DB_URL.replace("jdbc:", "", 1),
        user=DB_USER,
        password=DB_PASSWORD
    ) as connection:
        tables = get_tables(connection)
        dependencies = get_dependencies(connection)
        order = topological_sort(tables, dependencies)

        """
        print("Insertion order:") 
        for index, table in enumerate(order, 1):
            print(f"{index}. {table}")

        #use this if you only want to inspect the insertion order
        """

        print("\nInserting data:")
        for table in order:
            insert_file(connection, table)

    print("\nData insertion completed")


if __name__ == "__main__":
    main()
