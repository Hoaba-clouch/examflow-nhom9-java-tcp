"""Regenerate the idempotent SQL seed from the server's authored sample bank."""
from pathlib import Path
import re

root = Path(__file__).resolve().parent.parent
source = (root / 'server/src/main/java/vn/nhom9/quiz/server/QuestionBank.java').read_text(encoding='utf-8')
rows = re.findall(r'^\s*\{((?:"[^"\n]*",?)+)\},?\s*$', source, re.MULTILINE)
questions = [re.findall(r'"([^"\n]*)"', row) for row in rows]
assert len(questions) == 30 and all(len(row) == 6 for row in questions)
lines = ['-- Generated from QuestionBank.java. Safe to rerun; no deletion or overwriting.',
         'USE [QuizTcpNhom9];', 'GO', 'SET XACT_ABORT ON;', 'BEGIN TRANSACTION;']
for row in questions:
    values = ["N'" + value.replace("'", "''") + "'" for value in row]
    lines += [f'IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung={values[0]})',
              '    INSERT INTO dbo.CauHoi(NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)',
              '    VALUES (' + ','.join(values) + ');']
lines += ['COMMIT TRANSACTION;', 'GO', 'SELECT COUNT(*) AS ActiveQuestions FROM dbo.CauHoi WHERE HoatDong=1;', 'GO', '']
(root / 'database/02_seed.sql').write_text('\n'.join(lines), encoding='utf-8-sig')
print('Generated database/02_seed.sql: 30 questions')
