#!/usr/bin/env python3
# Package sanitized emulator evidence and derive conservative XML-bounds diagnostics.
# SPDX-FileCopyrightText: The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
import argparse
import json
import re
import xml.etree.ElementTree as ET
import zipfile
from itertools import combinations
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument('--evidence', required=True)
parser.add_argument('--jobs', required=True)
parser.add_argument('--out', required=True)
args = parser.parse_args()
root = Path(args.evidence)
out = Path(args.out)
out.mkdir(parents=True, exist_ok=True)
names = ('ui-baseline-light', 'ui-baseline-dark', 'ui-candidate-light', 'ui-candidate-dark')
expected = ('markup-idle', 'markup-idle-zh', 'markup-shapes', 'markup-density', 'markup-brush', 'markup-brush-scroll', 'markup-brush-small', 'markup-brush-small-scroll', 'markup-mosaic', 'markup-text-selected',
            'markup-text-black', 'markup-sticker', 'collage-two', 'collage-four', 'collage-four-layouts', 'collage-six', 'collage-selected', 'collage-small', 'collage-landscape',
            'markup-brush-zh', 'markup-shapes-zh', 'markup-text-zh', 'markup-mosaic-zh', 'markup-sticker-zh', 'collage-four-zh', 'collage-four-layouts-zh', 'collage-two-layouts', 'collage-six-layouts')
# The new dock exists only in the candidate; historical baseline stays unchanged.
candidate_dock = ('markup-text-imported-fonts', 'markup-text-imported-recreated', 'markup-text-crop-preview', 'markup-text-export',
                  'markup-text-fonts', 'markup-text-align-left', 'markup-text-align-center', 'markup-text-align-right',
                  'markup-dock-text-edit', 'markup-dock-text-color', 'markup-dock-text-background',
                  'markup-dock-brush', 'markup-dock-shapes', 'markup-dock-mosaic-effect',
                  'markup-dock-mosaic-width', 'markup-dock-sticker', 'markup-dock-text-restored',
                  'markup-dock-non-markup', 'markup-dock-categories', 'markup-dock-undo', 'markup-dock-redo',
                  'markup-dock-close', 'markup-dock-done', 'markup-dock-narrow-large-font',
                  'collage-preview-2', 'collage-preview-3', 'collage-preview-4', 'collage-preview-5',
                  'collage-preview-6', 'collage-preview-landscape', 'collage-preview-no-filmstrip', 'collage-preview-split',
                  'editor-markup-style', 'editor-adjust-style', 'editor-save-dialog-md3')

def expected_for(name):
    return expected + candidate_dock if name.startswith('ui-candidate-') else expected

pattern = re.compile(r'^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$')


def clean(text):
    text = re.sub(r'https?://\S+|file://\S+', '[url]', text, flags=re.I)
    text = re.sub(r'(?i)(bearer|token|password|secret|signature|sig|authorization)\s*[:= ]\s*\S+', r'\1=[redacted]', text)
    return text.replace('\r', ' ').replace('\n', ' ')[:450]


def clean_full(text, keep_lines=False):
    # Same redaction as clean(), plus content URIs, but bounded far above one assertion message.
    text = re.sub(r'(?i)\b(?:https?|file|content)://[^\s"\'<>,)]+', '[uri]', text)
    text = re.sub(r'(?i)(bearer|token|password|secret|signature|sig|authorization)\s*[:= ]\s*\S+', r'\1=[redacted]', text)
    text = text.replace('\r', ' ')
    if not keep_lines:
        text = text.replace('\n', ' ')
    return text[:200000]


def analyze(path, density):
    tree = ET.parse(path)
    found = []
    def visit(node, ancestry):
        attrs = node.attrib
        match = pattern.fullmatch(attrs.get('bounds', ''))
        if match and attrs.get('package') == 'org.lineageos.glimpse.dev' and attrs.get('clickable') == 'true' and attrs.get('enabled') == 'true':
            x1, y1, x2, y2 = map(int, match.groups())
            found.append({'id': attrs.get('resource-id') or attrs.get('content-desc') or attrs.get('text') or attrs.get('class', ''),
                          'bounds': [x1, y1, x2, y2], 'ancestry': ancestry, 'self': id(node)})
        for child in node:
            visit(child, ancestry + (id(node),))
    visit(tree.getroot(), ())
    minimum = density * 48 / 160
    small = [{'id': clean(x['id']), 'bounds': x['bounds']} for x in found
             if x['bounds'][2] - x['bounds'][0] < minimum or x['bounds'][3] - x['bounds'][1] < minimum]
    overlap = []
    for a, b in combinations(found, 2):
        if a['self'] in b['ancestry'] or b['self'] in a['ancestry']:
            continue
        x1, y1, x2, y2 = a['bounds']
        p1, q1, p2, q2 = b['bounds']
        if min(x2, p2) > max(x1, p1) and min(y2, q2) > max(y1, q1):
            overlap.append({'first': clean(a['id']), 'second': clean(b['id']), 'first_bounds': a['bounds'], 'second_bounds': b['bounds']})
    return {'clickable_nodes': len(found), 'small_candidates': small, 'overlap_candidates': overlap,
            'limitations': 'Visible accessibility bounds only; TouchDelegate, clipping, text truncation, and canvas occlusion require manual review.'}


reports = {}
for name in names:
    folder = root / name
    density_file = folder / 'wm-density.txt'
    density_text = density_file.read_text(errors='replace') if density_file.is_file() else ''
    densities = re.findall(r'(?:Physical|Override) density:\s*(\d+)', density_text)
    density = int(densities[-1]) if densities else None
    for item in expected_for(name):
        key = f'{name}/{item}'
        xml = folder / f'{item}.xml'
        png = folder / f'{item}.png'
        if not xml.is_file() or not png.is_file() or not density:
            reports[key] = {'status': 'missing screenshot, XML or density'}
        else:
            try:
                # The density scenario temporarily switches to 320 dpi, then restores it before collection.
                item_density = 320 if item == 'markup-density' else density
                reports[key] = {'status': 'analyzed', 'density_dpi': item_density, **analyze(xml, item_density)}
            except (ET.ParseError, ValueError) as error:
                reports[key] = {'status': 'invalid XML', 'error': clean(str(error))}
(out / 'bounds-report.json').write_text(json.dumps(reports, ensure_ascii=False, indent=2))

jobs_json = json.loads(Path(args.jobs).read_text())
job_rows = []
for job in jobs_json.get('jobs', []):
    if job['name'] == 'lint' or job['name'].startswith('screenshots ('):
        job_rows.append({'name': job['name'], 'status': job.get('conclusion') or job.get('status')})
(out / 'job-status.json').write_text(json.dumps(job_rows, indent=2))

lint = root / 'ui-lint-evidence' / 'lint-results-debug.xml'
lint_errors = []
if lint.is_file():
    try:
        for issue in ET.parse(lint).getroot().findall('issue'):
            if issue.get('severity') in ('Error', 'Fatal'):
                loc = issue.find('location')
                lint_errors.append({'id': issue.get('id'), 'message': clean(issue.get('message', '')),
                                    'line': loc.get('line') if loc is not None else None})
    except ET.ParseError:
        lint_errors.append({'id': 'parse-error', 'message': 'Lint report XML is invalid'})
else:
    lint_errors.append({'id': 'unavailable', 'message': 'Lint XML report was not captured'})
(out / 'lint-errors.json').write_text(json.dumps(lint_errors, ensure_ascii=False, indent=2))

with zipfile.ZipFile(out / 'ui-evidence.zip', 'w', compression=zipfile.ZIP_DEFLATED) as archive:
    for report in sorted((root / 'ui-unit-test-results').glob('*.xml')):
        archive.write(report, f'ui-unit-test-results/{report.name}')
    for name in names:
        folder = root / name
        for item in expected_for(name):
            for extension in ('png', 'xml'):
                file = folder / f'{item}.{extension}'
                if file.is_file():
                    archive.write(file, f'{name}/{file.name}')
        # Shape-import diagnostics are synthetic and captured even when the test fails.
        if name.startswith('ui-candidate-'):
            for file in (sorted(folder.glob('markup-shape-import-*.png')) + sorted(folder.glob('markup-shape-import-*.xml')) +
                         sorted(folder.glob('markup-custom-shape.png')) + sorted(folder.glob('markup-custom-shape.xml'))):
                if file.is_file():
                    archive.write(file, f'{name}/{file.name}')
        # Split-screen (freeform pane) captures and their measured geometry use synthetic fixtures.
        if name.startswith('ui-candidate-'):
            for file in (sorted(folder.glob('split-*.png')) + sorted(folder.glob('split-*.xml')) +
                         sorted(folder.glob('split-screen-status*.txt'))):
                if file.is_file():
                    archive.write(file, f'{name}/{file.name}')
        # Include only synthetic multitouch evidence and sanitized JUnit cases for this suite.
        for file in sorted(folder.glob('touch-*.png')) + sorted(folder.glob('touch-*-trace.txt')):
            if file.is_file():
                archive.write(file, f'{name}/{file.name}')
        suite = ET.Element('testsuite', name='MarkupMultiTouchInstrumentedTest')
        for report in sorted((folder / 'test-results').rglob('*.xml')):
            try:
                cases = ET.parse(report).getroot().iter('testcase')
                for case in cases:
                    if case.get('classname') != 'org.lineageos.glimpse.visual.MarkupMultiTouchInstrumentedTest':
                        continue
                    entry = ET.SubElement(suite, 'testcase', {
                        key: case.get(key, '') for key in ('classname', 'name', 'time')
                    })
                    for result in case:
                        if result.tag in ('failure', 'error', 'skipped'):
                            item = ET.SubElement(entry, result.tag, message=clean(result.get('message', '')))
                            item.text = clean(result.text or '')
            except ET.ParseError:
                continue
        if len(suite):
            archive.writestr(f'{name}/touch-junit.xml', ET.tostring(suite, encoding='utf-8', xml_declaration=True))
        # Selection screenshots and sanitized JUnit results use synthetic local photos.
        for file in (sorted(folder.glob('selection-sheet-*.png')) + sorted(folder.glob('selection-sheet-*.xml')) +
                     sorted(folder.glob('selection-trace-*.txt'))):
            if file.is_file():
                archive.write(file, f'{name}/{file.name}')
        selection_suite = ET.Element('testsuite', name='SelectionSheetInstrumentedTest')
        for report in sorted((folder / 'test-results').rglob('*.xml')):
            try:
                for case in ET.parse(report).getroot().iter('testcase'):
                    if case.get('classname') != 'org.lineageos.glimpse.visual.SelectionSheetInstrumentedTest':
                        continue
                    entry = ET.SubElement(selection_suite, 'testcase', {
                        key: case.get(key, '') for key in ('classname', 'name', 'time')
                    })
                    for result in case:
                        if result.tag in ('failure', 'error', 'skipped'):
                            item = ET.SubElement(entry, result.tag, message=clean(result.get('message', '')))
                            item.text = clean(result.text or '')
            except ET.ParseError:
                continue
        if len(selection_suite):
            archive.writestr(f'{name}/selection-junit.xml', ET.tostring(selection_suite, encoding='utf-8', xml_declaration=True))
        # Return individual Markup outcomes, including assumptions and failures.
        markup_suite = ET.Element('testsuite', name='MarkupUiScreenshotTest')
        for report in sorted((folder / 'test-results').rglob('*.xml')):
            try:
                for case in ET.parse(report).getroot().iter('testcase'):
                    if case.get('classname') != 'org.lineageos.glimpse.visual.UiScreenshotTest' or not case.get('name', '').startswith('markup'):
                        continue
                    entry = ET.SubElement(markup_suite, 'testcase', {
                        key: case.get(key, '') for key in ('classname', 'name', 'time')
                    })
                    for result in case:
                        if result.tag in ('failure', 'error', 'skipped'):
                            item = ET.SubElement(entry, result.tag, message=clean(result.get('message', '')))
                            item.text = clean(result.text or '')
            except ET.ParseError:
                continue
        if len(markup_suite):
            archive.writestr(f'{name}/markup-junit.xml', ET.tostring(markup_suite, encoding='utf-8', xml_declaration=True))
        # Preserve explicit collage JUnit outcomes, including failures and assumptions.
        collage_suite = ET.Element('testsuite', name='CollageUiScreenshotTest')
        for report in sorted((folder / 'test-results').rglob('*.xml')):
            try:
                for case in ET.parse(report).getroot().iter('testcase'):
                    if case.get('classname') != 'org.lineageos.glimpse.visual.UiScreenshotTest' or not case.get('name', '').startswith('collage'):
                        continue
                    entry = ET.SubElement(collage_suite, 'testcase', {
                        key: case.get(key, '') for key in ('classname', 'name', 'time')
                    })
                    for result in case:
                        if result.tag in ('failure', 'error', 'skipped'):
                            item = ET.SubElement(entry, result.tag, message=clean(result.get('message', '')))
                            item.text = clean(result.text or '')
            except ET.ParseError:
                continue
        if len(collage_suite):
            archive.writestr(f'{name}/collage-junit.xml', ET.tostring(collage_suite, encoding='utf-8', xml_declaration=True))
        # GIF timing suite: full JUnit outcomes (passes included) and its synthetic text evidence.
        # Messages are not truncated because each assertion joins every violation into one line.
        gif_suite = ET.Element('testsuite', name='GifTimingInstrumentedTest')
        for report in sorted((folder / 'test-results').rglob('*.xml')):
            try:
                for case in ET.parse(report).getroot().iter('testcase'):
                    if case.get('classname') != 'org.lineageos.glimpse.visual.GifTimingInstrumentedTest':
                        continue
                    entry = ET.SubElement(gif_suite, 'testcase', {
                        key: case.get(key, '') for key in ('classname', 'name', 'time')
                    })
                    for result in case:
                        if result.tag in ('failure', 'error', 'skipped'):
                            item = ET.SubElement(entry, result.tag, message=clean_full(result.get('message', '')))
                            item.text = clean_full(result.text or '', keep_lines=True)
            except ET.ParseError:
                continue
        if len(gif_suite):
            archive.writestr(f'{name}/gif-junit.xml', ET.tostring(gif_suite, encoding='utf-8', xml_declaration=True))
        for file in sorted(folder.glob('gif-*.txt')):
            if file.is_file():
                archive.writestr(f'{name}/{file.name}', clean_full(file.read_text(errors='replace'), keep_lines=True))
        for filename in ('wm-size.txt', 'wm-density.txt', 'font-scale.txt', 'night-mode.txt', 'failure-tail.txt', 'failure-stacks.txt',
                         'google-photos-status.txt', 'google-photos-error.txt', 'google-photos-start.png', 'google-photos-start.xml',
                         'google-photos-after-back.png', 'google-photos-after-back.xml',
                         'google-photos-photo-view.png', 'google-photos-photo-view.xml',
                         'google-photos-edit.png', 'google-photos-edit.xml',
                         'google-photos-edit-scrolled.png', 'google-photos-edit-scrolled.xml',
                         'google-photos-markup.png', 'google-photos-markup.xml',
                         'google-photos-markup-pen.png', 'google-photos-markup-pen.xml'):
            file = folder / filename
            if file.is_file():
                archive.write(file, f'{name}/{filename}')
    # Public APK identity diagnostics only; never include the binary or signing keys here.
    for filename in ('badging.txt', 'signer.txt', 'commit.txt'):
        file = root / 'ui-apk' / filename
        if file.is_file():
            archive.write(file, 'ui-apk/' + filename)
    lint_tail = root / 'ui-lint-evidence' / 'failure-tail.txt'
    if lint_tail.is_file():
        archive.write(lint_tail, 'ui-lint-evidence/failure-tail.txt')
    for filename in ('bounds-report.json', 'job-status.json', 'lint-errors.json'):
        archive.write(out / filename, filename)
