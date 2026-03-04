#!/usr/bin/env python3
"""
Deduplicate repeated Test Case ID blocks in Schemathesis JUnit XML failure/error messages.
If the 2nd (or later) failure contains the same Test Case ID as a previous failure,
remove that duplicate block from the later failure's message only. Keep all failure
elements; only trim duplicate content from subsequent ones.
"""
import re
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import List, Tuple

# Pattern: "N. Test Case ID: <alphanumeric_id>" (ID is typically 6 chars like lSjkGE, Jj4z0l)
TEST_CASE_ID_PATTERN = re.compile(r'\d+\.\s*Test Case ID:\s*([a-zA-Z0-9]+)', re.IGNORECASE)


def extract_blocks_by_test_case_id(text: str) -> List[Tuple[str, str]]:
    """
    Split message text into blocks by "N. Test Case ID: xxx", return list of (id, full_block).
    Each block includes the "N. Test Case ID: id" header and all content until the next such header.
    """
    if not text or 'Test Case ID:' not in text:
        return [(None, text)] if text.strip() else []

    blocks = []
    last_end = 0
    for m in TEST_CASE_ID_PATTERN.finditer(text):
        id_ = m.group(1)
        start = m.start()
        if start > last_end and last_end == 0:
            # Leading text before first "Test Case ID:"
            prefix = text[:start].strip()
            if prefix:
                blocks.append((None, prefix))
        elif start > last_end:
            # Content between two matches belongs to previous block (already appended)
            pass
        last_end = m.end()
        # Content for this ID: from this match to the next match or end
        next_m = TEST_CASE_ID_PATTERN.search(text, m.end())
        end = next_m.start() if next_m else len(text)
        block_content = text[m.start():end].rstrip()
        blocks.append((id_, block_content))

    return blocks


def rebuild_message_from_blocks(blocks: List[Tuple[str, str]]) -> str:
    """Rebuild a single message string from blocks, renumbering as 1., 2., ..."""
    if not blocks:
        return ''
    parts = []
    n = 1
    for bid, content in blocks:
        if bid is not None:
            content_renum = re.sub(r'^\d+\.\s*', f'{n}. ', content, count=1)
            parts.append(content_renum)
            n += 1
        else:
            parts.append(content)
    return '\n\n'.join(parts)


def remove_duplicate_blocks_from_later_messages(
    elements_with_messages: List[Tuple[ET.Element, str]],
) -> List[ET.Element]:
    """
    For each failure/error element (in order), remove from its message any Test Case ID
    block that already appeared in a previous element. Returns list of elements that
    ended up with empty message (caller may remove them).
    """
    seen_ids = set()
    to_remove = []
    for el, msg in elements_with_messages:
        if not (msg or msg.strip()):
            continue
        blocks = extract_blocks_by_test_case_id(msg)
        # Keep only blocks whose Test Case ID was not seen in any previous failure/error
        new_blocks = []
        for bid, content in blocks:
            if bid is not None:
                if bid in seen_ids:
                    continue
                seen_ids.add(bid)
            new_blocks.append((bid, content))
        # All IDs from this message (including duplicates we removed) count as seen for later
        for bid, _ in blocks:
            if bid is not None:
                seen_ids.add(bid)
        new_msg = rebuild_message_from_blocks(new_blocks)
        if not new_msg.strip():
            to_remove.append(el)
        else:
            el.set('message', new_msg)
    return to_remove


def process_junit_file(path: Path) -> None:
    tree = ET.parse(path)
    root = tree.getroot()

    for suite in root.findall('.//testsuite'):
        for tc in suite.findall('testcase'):
            failures = list(tc.findall('failure'))
            errors = list(tc.findall('error'))
            # Preserve order: failures first, then errors (as in XML)
            elements_with_messages = []
            for el in failures + errors:
                msg = el.get('message')
                if msg:
                    elements_with_messages.append((el, msg))

            if not elements_with_messages:
                continue

            to_remove = remove_duplicate_blocks_from_later_messages(elements_with_messages)
            for el in to_remove:
                tc.remove(el)

    # Recalculate failures/errors counts at root and suite level
    total_failures = sum(1 for _ in root.findall('.//testcase/failure'))
    total_errors = sum(1 for _ in root.findall('.//testcase/error'))
    for suite in root.findall('.//testsuite'):
        fc = sum(1 for _ in suite.findall('testcase/failure'))
        ec = sum(1 for _ in suite.findall('testcase/error'))
        suite.set('failures', str(fc))
        suite.set('errors', str(ec))
    root.set('failures', str(total_failures))
    root.set('errors', str(total_errors))

    tree.write(
        path,
        encoding='utf-8',
        default_namespace='',
        xml_declaration=True,
        method='xml',
    )
    # Restore pretty-print: default write is one line. Read and re-indent if desired.
    with open(path, 'r', encoding='utf-8') as f:
        raw = f.read()
    # Keep declaration and structure; simple newline after declaration
    if raw.startswith('<?xml') and '?>\n' not in raw[:80]:
        raw = raw.replace('?>', '?>\n', 1)
    with open(path, 'w', encoding='utf-8') as f:
        f.write(raw)


if __name__ == '__main__':
    import sys
    if len(sys.argv) >= 2:
        junit_path = Path(sys.argv[1]).resolve()
    else:
        junit_path = Path(__file__).resolve().parent / 'junit.xml'
    if not junit_path.exists():
        print(f'Error: file not found: {junit_path}', file=sys.stderr)
        sys.exit(1)
    process_junit_file(junit_path)
    print(f'Done: {junit_path} updated with deduplicated Test Case ID messages.')
