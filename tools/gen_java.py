# Собирает Balisong.java из разметки кадров (tools/keys.py). Запуск из корня проекта.
import sys; sys.path.insert(0, 'tools')
from keys import rows
table = '\n'.join('\t\t{%s},' % ', '.join(map(str, r)) for r in rows())
src = open('tools/Balisong.template', encoding='utf-8').read().replace('@TABLE@', table)
open('src/main/java/com/nightvisual/Balisong.java', 'w', encoding='utf-8').write(src)
