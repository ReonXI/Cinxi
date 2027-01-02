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
    require(n >= 102 and args.archive.name == f'Cinxi-{patch}-{kind}.zip', 'Unexpected patch filename')
    gradle = (root/'app/build.gradle.kts').read_text(encoding='utf-8')
    require(re.findall(r'^\s*versionCode\s*=\s*(\d+)\s*$', gradle, re.M) == [str(n)], 'Stale versionCode')
    require(re.findall(r'^\s*versionName\s*=\s*"([^"]+)"\s*$', gradle, re.M)
            == [f'1.0.0-cinxi-beta.22.{n}'], 'Stale versionName')
    about = 'app/src/main/java/com/cinxi/app/settings/SettingsScreen.kt'
    require('Text(BuildConfig.VERSION_NAME,' in (root/about).read_text(encoding='utf-8'), 'Check About version binding')
    public = (root/'release.md').read_text(encoding='utf-8')
    current = f'**Current source** `1.0.0-cinxi-beta.22.{n}` · versionCode {n}'
    require([line for line in public.splitlines() if line.startswith('**Current source**')] == [current],
            'Stale public setup guide')
    entries = re.findall(r'^### Patch (\d+) · (.+)$', public, re.M)
    require(entries and entries[0][0] == str(n) and sum(i == str(n) for i, _ in entries) == 1,
            'Expected one current patch entry at top of history')
    require('release.md' in (root/'AGENTS.md').read_text(encoding='utf-8'), 'Checklist link missing')
    require('## Release checklist' in public and 'release.md#release-checklist' in (root/'README.md').read_text(encoding='utf-8'), 'Checklist link incomplete')
    require(f'current_patch = {n}' in (root/'scripts/check-source.py').read_text(encoding='utf-8').splitlines(),
            'Source check version mismatch')
    guide = root/'AGENTS.md'
    require(guide.is_file(), 'Missing private design guide')
    instructions = guide.read_text(encoding='utf-8')
    require('scripts/check-patch.py' in instructions, 'Missing archive instructions')
    text = instructions.partition('## Private design and organisation')[2].strip()
    count = n - 85
    require(f'Review counter **{count}** · Last reviewed for **{patch}**' in text, 'Stale guide header')
    lessons = text.partition('### Lessons')[2]
    require(lessons.count(f'**{patch}**') == 1 and lessons.strip().splitlines()[-1].startswith(
        f'{count}. **{patch}** '), 'Missing or duplicate lesson')
    require(text.splitlines()[0].endswith(' · ' + entries[0][1]), 'Guide and public dates differ')
    mistakes = text.partition('### Mistakes to avoid')[2].partition('### Lessons')[0]
    require(f'**{patch}**' in mistakes, 'Missing current mistake to avoid')
    ignores = (root/'.gitignore').read_text(encoding='utf-8').splitlines()
    local = ['.gitignore','AGENTS.md','CINXI.md','CINXI_RELEASE.md','cinxip.md']
    require({'/'+name for name in local} <= set(ignores), 'Missing local-only rule')
    require({'CINXI_DESIGN*.md',f'Cinxi-beta.*-{kind}.zip'} <= set(ignores), 'Missing privacy rule')
    if (root/'.git').exists():
        tracked = subprocess.check_output(['git','ls-files','--',*[':(icase)'+name for name in local+['CINXI_DESIGN*.md']]],cwd=root)
        require(not tracked, 'Remove local-only files from the index before sharing: '+tracked.decode().strip())
        for name in local:
            subprocess.run(['git','check-ignore','-q',name],cwd=root,check=True)
        require(subprocess.run(['git','check-ignore','--no-index','-q','release.md'],cwd=root).returncode == 1,
                'Public release guide is ignored')
    required = {'README.md','release.md','AGENTS.md','.gitignore','app/build.gradle.kts','scripts/check-patch.py','scripts/check-source.py'}
    with ZipFile(args.archive) as z:
        names = z.namelist()
        require(len(names) == len({name.casefold() for name in names}), 'Duplicate ZIP entry')
        require(required <= set(names), 'Missing version or maintainer files')
        require(not any(name.lower().endswith('/cinxip.md') for name in names), 'Unexpected private guide copy')
        for name in names:
            require(name in required or (name.startswith('app/src/main/') and
                    Path(name).suffix in {'.kt','.xml','.webp','.png','.jpg','.ttf','.otf'}), f'Unexpected entry {name}')
            require(not any(part in ('', '.', '..') for part in name.split('/')) and chr(92) not in name,
                    'Invalid ZIP path')
            require(z.read(name) == (root/name).read_bytes(), f'Stale file {name}')
    print(f'{patch} version, private review and archive checks passed.')


if __name__ == '__main__':
    main()
