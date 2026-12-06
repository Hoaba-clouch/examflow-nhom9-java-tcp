"""Regenerate the idempotent SQL seed from the server's authored sample bank."""
from pathlib import Path
import re

root = Path(__file__).resolve().parent.parent
source = (root / 'server/src/main/java/vn/nhom9/quiz/server/QuestionBank.java').read_text(encoding='utf-8')
rows = re.findall(r'^\s*\{((?:"[^"\n]*",?)+)\},?\s*$', source, re.MULTILINE)
questions = [re.findall(r'"([^"\n]*)"', row) for row in rows]
assert len(questions) == 30 and all(len(row) == 6 for row in questions)
topic_rule = re.search(r'case\s+([\d,\s]+)\s*->\s*"([^"]+)";\s*default\s*->\s*"([^"]+)"', source)
assert topic_rule, 'Update the generator when the authored seed topic rules change'
explicit_ids = {int(value.strip()) for value in topic_rule[1].split(',')}
lines = ['-- Generated from QuestionBank.java. Safe to rerun; no deletion or overwriting.',
         'USE [QuizTcpNhom9];', 'GO', 'SET XACT_ABORT ON;', 'BEGIN TRANSACTION;']
for number, row in enumerate(questions, 1):
    topic = topic_rule[2] if number in explicit_ids else topic_rule[3]
    values = ["N'" + value.replace("'", "''") + "'" for value in row]
    lines += [f'IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung={values[0]})',
              '    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)',
              "    VALUES (N'" + topic.replace("'", "''") + "'," + ','.join(values) + ');']
lines += ['COMMIT TRANSACTION;', 'GO', 'SELECT COUNT(*) AS ActiveQuestions FROM dbo.CauHoi WHERE HoatDong=1;', 'GO', '']
(root / 'database/02_seed.sql').write_text('\n'.join(lines), encoding='utf-8')
print('Generated database/02_seed.sql: 30 questions across two topics')
