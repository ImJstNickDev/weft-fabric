"""How the commands store their results."""
import contextlib
import io
import json
import pathlib
import tempfile
import unittest
from unittest import mock

from weftkit import report


class ReportTest(unittest.TestCase):
    def test_two_in_the_same_second_have_a_file_each(self):
        with tempfile.TemporaryDirectory() as folder, mock.patch("weftkit.report.setting_path", return_value=pathlib.Path(folder)), \
                contextlib.redirect_stdout(io.StringIO()):
            for part in range(3):
                report.save("machines", True, part=part)
            self.assertEqual({0, 1, 2}, {json.loads(file.read_text())["part"] for file in pathlib.Path(folder).iterdir()})
