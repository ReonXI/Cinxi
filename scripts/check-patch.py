"""Maintainer-only preflight. Run with the intended patch number and final ZIP."""
from pathlib import Path
import argparse
import re
import subprocess
from zipfile import ZipFile

root = Path(__file__).resolve().parents[1]


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('number', type=int)
    parser.add_argument('archive', type=Path)
    parser.add_argument('--changes', action='store_true', help='Private update from the previous patch')
    args = parser.parse_args()
    n = args.number
    patch = f'beta.22-{n}'
    kind = 'changes' if args.changes else 'cumulative'
    require(n >= 103 and args.archive.name == f'Cinxi-{patch}-{kind}.zip', 'Unexpected patch filename')
    gradle = (root/'app/build.gradle.kts').read_text(encoding='utf-8')
    require(re.findall(r'^\s*versionCode\s*=\s*(\d+)\s*$', gradle, re.M) == [str(n)], 'Stale versionCode')
    require(re.findall(r'^\s*versionName\s*=\s*"([^"]+)"\s*$', gradle, re.M)
            == [f'1.0.0-cinxi-beta.22.{n}'], 'Stale versionName')
    about = 'app/src/main/java/com/cinxi/app/settings/SettingsScreen.kt'
    require('Text(BuildConfig.VERSION_NAME,' in (root/about).read_text(encoding='utf-8'), 'Check About version binding')
    private = ['AGENTS.override.md']
    require(all((root/f).is_file() for f in private), 'Missing private handoff document')
    summary = (root/'release.md').read_text(encoding='utf-8')
    require(summary.startswith(f'# Cinxi · 1.0.0-cinxi-beta.22.{n}\n'), 'Stale release title')
    require(re.findall(r'^## (.+)$', summary, re.M) == ['Major updates','Release checklist'],
            'Keep the detailed patch history in the override')
    instructions = (root/'AGENTS.override.md').read_text(encoding='utf-8')
    require('scripts/check-patch.py' in instructions, 'Missing archive instructions')
    record = instructions.partition('## Version record')[2].partition('## Private design and organisation')[0]
    current = f'**Current source** `1.0.0-cinxi-beta.22.{n}` · versionCode {n}'
    require([line for line in record.splitlines() if line.startswith('**Current source**')] == [current],
            'Stale private version record')
    entries = re.findall(r'^### Patch (\d+)$',record,re.M)
    require(entries and entries[0] == str(n) and entries.count(str(n)) == 1, 'Check private patch history')
    require(f'current_patch = {n}' in (root/'scripts/check-source.py').read_text(encoding='utf-8').splitlines(),
            'Source check version mismatch')
    text = instructions.partition('## Private design and organisation')[2].strip()
    count = n - 85
    require(f'Review counter **{count}** · Last reviewed for **{patch}**' in text, 'Stale guide header')
    lessons = text.partition('### Lessons')[2].partition('## Historical archive')[0]
    require(lessons.count(f'**{patch}**') == 1 and lessons.strip().splitlines()[-1].startswith(
        f'{count}. **{patch}** '), 'Missing or duplicate lesson')
    mistakes = text.partition('### Mistakes to avoid')[2].partition('### Lessons')[0]
    require(f'**{patch}**' in mistakes, 'Missing current mistake to avoid')
    if (root/'.git').exists():
        tracked = subprocess.check_output(['git','ls-files','--',*[':(icase)'+name for name in private]],cwd=root)
        require(not tracked, 'Private file already tracked: '+tracked.decode().strip())
        for name in private:
            require(subprocess.run(['git','check-ignore','-q',name],cwd=root).returncode==0,
                    f'Add /{name} to .git/info/exclude')
        require(subprocess.run(['git','check-ignore','--no-index','-q','release.md'],cwd=root).returncode==1,
                'Remove /release.md from local exclusions so the public summary can be tracked')
    required = {*private,'release.md','app/build.gradle.kts','scripts/check-patch.py','scripts/check-source.py'}
    with ZipFile(args.archive) as z:
        names = z.namelist()
        require(len(names) == len({name.casefold() for name in names}), 'Duplicate ZIP entry')
        require(required <= set(names), 'Missing version or maintainer files')
        require(not any(name.lower().endswith('/cinxip.md') for name in names), 'Unexpected private guide copy')
        for name in names:
            require(name in required or name == 'README.md' or (name.startswith('app/src/main/') and
                    Path(name).suffix in {'.kt','.xml','.webp','.png','.jpg','.ttf','.otf'}), f'Unexpected entry {name}')
            require(not any(part in ('', '.', '..') for part in name.split('/')) and chr(92) not in name,
                    'Invalid ZIP path')
            require(z.read(name) == (root/name).read_bytes(), f'Stale file {name}')
    print(f'{patch} version, private review and archive checks passed.')


if __name__ == '__main__':
    main()
