"""Validation tests for the local-only catalog importer (no Docker required)."""

import csv
import importlib.util
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch


SPEC = importlib.util.spec_from_file_location(
    "local_compatibility", Path(__file__).resolve().parents[1] / "local-compatibility.py",
)
setup = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(setup)
PART_ID = "11111111-1111-1111-1111-111111111111"


class ImportValidationTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.directory = Path(self.temp.name)

    def dump(self, contents):
        path = self.directory / "catalog.sql"
        path.write_text(contents)
        return path

    def test_extracts_only_catalog_copy_data_and_ignores_dump_commands(self):
        path = self.dump(
            'SET transaction_timeout = 0;\nSET session_replication_role = replica;\n'
            'DROP TABLE public.users;\n'
            'COPY "public"."catalog_parts" ("id", "category", "name") FROM stdin;\n'
            f'{PART_ID}\tcase\tA case\n\\.\n'
        )
        blocks = setup.read_dump(path)
        self.assertEqual(blocks, {"catalog_parts": (["id", "category", "name"], [f"{PART_ID}\tcase\tA case\n"])})

    def test_rejects_account_data_and_unterminated_copy(self):
        for contents in [
            'COPY "public"."users" ("id") FROM stdin;\n',
            'COPY "public"."catalog_parts" ("id") FROM stdin;\n' + PART_ID + '\n',
        ]:
            with self.subTest(contents=contents), self.assertRaises(ValueError):
                setup.read_dump(self.dump(contents))

    def csv_file(self, row):
        with (self.directory / "cpu_details.csv").open("w", newline="") as output:
            writer = csv.DictWriter(output, fieldnames=["part_id", "socket"])
            writer.writeheader()
            writer.writerow(row)

    def test_rejects_unknown_csv_ids_and_wrong_categories(self):
        for category, part_id in [("cpu", "22222222-2222-2222-2222-222222222222"), ("memory", PART_ID)]:
            self.csv_file({"part_id": part_id, "socket": "AM4"})
            blocks = {"catalog_parts": (["id", "category"], [f"{PART_ID}\t{category}\n"])}
            with self.subTest(category=category), patch.object(setup, "CSV_TABLES", {"cpu_details"}), self.assertRaises(ValueError):
                setup.validate_ids(blocks, self.directory)

    def test_rejects_duplicate_base_ids(self):
        blocks = {"catalog_parts": (["id", "category"], [f"{PART_ID}\tcpu\n"] * 2)}
        with self.assertRaisesRegex(ValueError, "Duplicate ID"):
            setup.validate_ids(blocks, self.directory)

    def test_child_environment_overrides_remote_defaults_without_changing_parent(self):
        with patch.dict(setup.os.environ, {"COMPOSE_DB_URL": "jdbc:postgresql://remote/db", "EXPO_PUBLIC_API_URL": "https://remote/api/v1"}):
            child = setup.compose_env()
            self.assertEqual(child["COMPOSE_DB_URL"], "jdbc:postgresql://db:5432/buildapc")
            self.assertEqual(child["EXPO_PUBLIC_API_URL"], "http://localhost:8080/api/v1")
            self.assertEqual(setup.os.environ["COMPOSE_DB_URL"], "jdbc:postgresql://remote/db")


if __name__ == "__main__":
    unittest.main()
