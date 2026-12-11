#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.11"
# dependencies = [
#     "tree-sitter>=0.23",
#     "tree-sitter-kotlin>=1.0",
# ]
# ///
"""Report Kotlin functions exceeding the Sonar Cognitive Complexity threshold.

Implements the SonarSource Cognitive Complexity specification (kotlin:S3776)
over a tree-sitter-kotlin AST so every increment and nesting level can be
inspected line by line.

Usage:
    uv run tools/check_complexity.py                      # scan the repository
    uv run tools/check_complexity.py jobs                 # scan given paths
    uv run tools/check_complexity.py --explain file.kt    # show increment details
    uv run tools/check_complexity.py --max-complexity 10  # custom threshold
    uv run tools/check_complexity.py --all --no-fail      # list every function
"""

from __future__ import annotations

import argparse
import json
import os
import sys
from dataclasses import asdict, dataclass
from pathlib import Path

import tree_sitter
import tree_sitter_kotlin

DEFAULT_MAX_COMPLEXITY = 15
DEFAULT_SUFFIXES = (".kt",)
SKIPPED_DIRECTORIES = {
    ".git",
    ".gradle",
    ".idea",
    ".kotlin",
    ".qodana",
    "build",
    "out",
    "node_modules",
    "generated",
}
SKIPPED_DIRECTORY_NAMES = {"guidelines"}
COMMENT_NODE_TYPES = {"line_comment", "multiline_comment"}
CONTAINER_NODE_TYPES = {
    "class_declaration",
    "object_declaration",
    "companion_object",
    "enum_entry",
}
LOGICAL_OPERATORS = {b"&&", b"||"}

_LANGUAGE = tree_sitter.Language(tree_sitter_kotlin.language())


@dataclass(frozen=True)
class Increment:
    line: int
    reason: str
    base: int
    nesting: int

    @property
    def total(self) -> int:
        return self.base + self.nesting


@dataclass(frozen=True)
class FunctionReport:
    path: str
    name: str
    line: int
    complexity: int
    increments: tuple[Increment, ...]


def is_scannable(path: Path, suffixes: tuple[str, ...]) -> bool:
    return path.suffix in suffixes


def walk(root: Path, suffixes: tuple[str, ...]) -> list[Path]:
    if root.is_file():
        return [root] if is_scannable(root, suffixes) else []

    files: list[Path] = []
    for current, directories, names in os.walk(root):
        directories[:] = sorted(
            directory
            for directory in directories
            if directory not in SKIPPED_DIRECTORIES
            and directory not in SKIPPED_DIRECTORY_NAMES
        )
        files.extend(
            Path(current, name)
            for name in sorted(names)
            if is_scannable(Path(name), suffixes)
        )
    return files


def _node_line(node: tree_sitter.Node) -> int:
    return node.start_point[0] + 1


def _code_children(node: tree_sitter.Node) -> list[tree_sitter.Node]:
    return [child for child in node.children if child.type not in COMMENT_NODE_TYPES]


def _named_children(node: tree_sitter.Node) -> list[tree_sitter.Node]:
    return [
        child
        for child in node.children
        if child.is_named and child.type not in COMMENT_NODE_TYPES
    ]


def _direct_identifier(node: tree_sitter.Node) -> str | None:
    for child in node.children:
        if child.type in {"identifier", "simple_identifier"}:
            return child.text.decode("utf-8", errors="replace")
    return None


def _property_name(prop_node: tree_sitter.Node) -> str:
    for child in prop_node.children:
        if child.type == "variable_declaration":
            ident = _direct_identifier(child)
            if ident:
                return ident
        if child.type == "multi_variable_declaration":
            return "(destructured)"
    return "<property>"


def _container_name(node: tree_sitter.Node) -> str:
    if node.type == "companion_object":
        return _direct_identifier(node) or "Companion"
    return _direct_identifier(node) or "<anonymous>"


class _ComplexityVisitor:
    def __init__(self, function_name: str | None) -> None:
        self.function_name = function_name
        self.increments: list[Increment] = []

    def add(self, node: tree_sitter.Node, reason: str, nesting: int = 0) -> None:
        self.increments.append(
            Increment(line=_node_line(node), reason=reason, base=1, nesting=nesting)
        )

    def visit(self, node: tree_sitter.Node, nesting: int) -> None:
        node_type = node.type

        if node_type == "if_expression":
            self._visit_if(node, nesting, is_else_if=False)
        elif node_type == "when_expression":
            self._visit_when(node, nesting)
        elif node_type == "for_statement":
            self._visit_for(node, nesting)
        elif node_type == "while_statement":
            self._visit_while(node, nesting)
        elif node_type == "do_while_statement":
            self._visit_do_while(node, nesting)
        elif node_type == "try_expression":
            self._visit_try(node, nesting)
        elif node_type == "catch_block":
            self._visit_catch(node, nesting)
        elif node_type == "binary_expression" and self._binary_logical_op(node) is not None:
            self._visit_logical_chain(node, nesting)
        elif node_type == "labeled_expression":
            self._visit_labeled(node, nesting)
        elif node_type in {"lambda_literal", "anonymous_function"}:
            self._visit_children(node, nesting + 1)
        elif node_type in {"function_declaration", "object_literal"}:
            self._visit_nested_scope(node, nesting + 1)
        elif node_type == "call_expression":
            self._visit_call(node, nesting)
        else:
            self._visit_children(node, nesting)

    def _visit_children(self, node: tree_sitter.Node, nesting: int) -> None:
        for child in node.children:
            if child.type not in COMMENT_NODE_TYPES:
                self.visit(child, nesting)

    def _visit_nested_scope(self, node: tree_sitter.Node, nesting: int) -> None:
        saved_name = self.function_name
        self.function_name = None
        try:
            self._visit_children(node, nesting)
        finally:
            self.function_name = saved_name

    def _visit_if(self, node: tree_sitter.Node, nesting: int, *, is_else_if: bool) -> None:
        children = _code_children(node)
        if is_else_if:
            self.add(node, "else if", nesting=0)
        else:
            self.add(node, "if", nesting=nesting)

        else_idx = next(
            (i for i, child in enumerate(children) if not child.is_named and child.text == b"else"),
            None,
        )
        rparen_idx = next(
            (i for i, child in enumerate(children) if not child.is_named and child.text == b")"),
            None,
        )

        # Condition sits inside (...) before the closing parenthesis.
        cond_end = rparen_idx if rparen_idx is not None else len(children)
        for child in children[:cond_end]:
            if child.is_named:
                self.visit(child, nesting)

        # Then-branch sits between ')' and 'else' (or end of node).
        then_start = (rparen_idx + 1) if rparen_idx is not None else 1
        then_end = else_idx if else_idx is not None else len(children)
        for child in children[then_start:then_end]:
            if child.is_named:
                self.visit(child, nesting + 1)

        if else_idx is not None:
            else_tok = children[else_idx]
            else_branches = [child for child in children[else_idx + 1 :] if child.is_named]
            if len(else_branches) == 1 and else_branches[0].type == "if_expression":
                self._visit_if(else_branches[0], nesting, is_else_if=True)
            else:
                self.add(else_tok, "else", nesting=0)
                for branch in else_branches:
                    self.visit(branch, nesting + 1)

    def _visit_when(self, node: tree_sitter.Node, nesting: int) -> None:
        self.add(node, "when", nesting=nesting)
        for child in _named_children(node):
            if child.type == "when_subject":
                self.visit(child, nesting)
            elif child.type == "when_entry":
                self._visit_children(child, nesting + 1)
            else:
                self.visit(child, nesting)

    def _visit_for(self, node: tree_sitter.Node, nesting: int) -> None:
        self.add(node, "for", nesting=nesting)
        children = _code_children(node)
        rparen_idx = next(
            (i for i, child in enumerate(children) if not child.is_named and child.text == b")"),
            None,
        )
        if rparen_idx is None:
            self._visit_children(node, nesting + 1)
            return
        for child in children[:rparen_idx]:
            if child.is_named:
                self.visit(child, nesting)
        for child in children[rparen_idx + 1 :]:
            if child.is_named:
                self.visit(child, nesting + 1)

    def _visit_while(self, node: tree_sitter.Node, nesting: int) -> None:
        self.add(node, "while", nesting=nesting)
        children = _code_children(node)
        rparen_idx = next(
            (i for i, child in enumerate(children) if not child.is_named and child.text == b")"),
            None,
        )
        if rparen_idx is None:
            self._visit_children(node, nesting + 1)
            return
        for child in children[:rparen_idx]:
            if child.is_named:
                self.visit(child, nesting)
        for child in children[rparen_idx + 1 :]:
            if child.is_named:
                self.visit(child, nesting + 1)

    def _visit_do_while(self, node: tree_sitter.Node, nesting: int) -> None:
        self.add(node, "do-while", nesting=nesting)
        children = _code_children(node)
        while_idx = next(
            (
                i
                for i, child in enumerate(children)
                if not child.is_named and child.text == b"while"
            ),
            None,
        )
        if while_idx is None:
            self._visit_children(node, nesting + 1)
            return
        for child in children[:while_idx]:
            if child.is_named:
                self.visit(child, nesting + 1)
        for child in children[while_idx + 1 :]:
            if child.is_named:
                self.visit(child, nesting)

    def _visit_try(self, node: tree_sitter.Node, nesting: int) -> None:
        for child in _named_children(node):
            self.visit(child, nesting)

    def _visit_catch(self, node: tree_sitter.Node, nesting: int) -> None:
        self.add(node, "catch", nesting=nesting)
        for child in _named_children(node):
            if child.type == "block":
                self.visit(child, nesting + 1)

    @staticmethod
    def _binary_logical_op(node: tree_sitter.Node) -> bytes | None:
        for child in node.children:
            if not child.is_named and child.text in LOGICAL_OPERATORS:
                return child.text
        return None

    def _collect_logical_chain(
        self,
        node: tree_sitter.Node,
        items: list[tuple[str, tree_sitter.Node]],
        leaves: list[tree_sitter.Node],
    ) -> None:
        if node.type == "parenthesized_expression":
            inner = _named_children(node)
            if len(inner) == 1:
                self._collect_logical_chain(inner[0], items, leaves)
                return
        if node.type == "binary_expression":
            op = self._binary_logical_op(node)
            if op is not None:
                named = _named_children(node)
                if len(named) == 2:
                    self._collect_logical_chain(named[0], items, leaves)
                    op_node = next(
                        child
                        for child in node.children
                        if not child.is_named and child.text == op
                    )
                    items.append((op.decode("ascii"), op_node))
                    self._collect_logical_chain(named[1], items, leaves)
                    return
        leaves.append(node)

    def _visit_logical_chain(self, node: tree_sitter.Node, nesting: int) -> None:
        ops: list[tuple[str, tree_sitter.Node]] = []
        leaves: list[tree_sitter.Node] = []
        self._collect_logical_chain(node, ops, leaves)

        prev_op: str | None = None
        for op, op_node in ops:
            if op != prev_op:
                self.add(op_node, op, nesting=0)
                prev_op = op

        for leaf in leaves:
            self.visit(leaf, nesting)

    def _visit_labeled(self, node: tree_sitter.Node, nesting: int) -> None:
        for child in node.children:
            if child.type == "label":
                text = child.text.decode("utf-8", errors="replace")
                if text.startswith("break@") or text.startswith("continue@"):
                    self.add(node, text.rstrip("@"), nesting=0)
                    break
        self._visit_children(node, nesting)

    def _visit_call(self, node: tree_sitter.Node, nesting: int) -> None:
        if self.function_name is not None:
            callee = _named_children(node)[0] if _named_children(node) else None
            if callee is not None and self._is_self_call(callee, self.function_name):
                self.add(callee, "recursion", nesting=0)
        self._visit_children(node, nesting)

    @staticmethod
    def _is_self_call(callee: tree_sitter.Node, fn_name: str) -> bool:
        if callee.type in {"identifier", "simple_identifier"}:
            return callee.text.decode("utf-8", errors="replace") == fn_name
        if callee.type == "navigation_expression":
            parts = _named_children(callee)
            if (
                len(parts) == 2
                and parts[0].type == "this_expression"
                and parts[1].type in {"identifier", "simple_identifier"}
            ):
                return parts[1].text.decode("utf-8", errors="replace") == fn_name
        return False


def _score_body(
    body_node: tree_sitter.Node | None,
    function_name: str | None,
) -> tuple[Increment, ...]:
    if body_node is None:
        return ()
    visitor = _ComplexityVisitor(function_name=function_name)
    visitor.visit(body_node, nesting=0)
    return tuple(visitor.increments)


def _qualify(scope: tuple[str, ...], name: str) -> str:
    return ".".join((*scope, name)) if scope else name


def _collect_from_node(
    node: tree_sitter.Node,
    path: str,
    scope: tuple[str, ...],
    reports: list[FunctionReport],
) -> None:
    node_type = node.type

    if node_type in CONTAINER_NODE_TYPES:
        next_scope = (*scope, _container_name(node))
        for child in _named_children(node):
            _collect_from_node(child, path, next_scope, reports)
        return

    if node_type == "function_declaration":
        fn_name = _direct_identifier(node) or "<anonymous>"
        body = next((c for c in _named_children(node) if c.type == "function_body"), None)
        if body is not None:
            increments = _score_body(body, fn_name)
            reports.append(
                FunctionReport(
                    path=path,
                    name=_qualify(scope, fn_name),
                    line=_node_line(node),
                    complexity=sum(inc.total for inc in increments),
                    increments=increments,
                )
            )
        return

    if node_type == "property_declaration":
        prop_name = _property_name(node)
        for child in _named_children(node):
            if child.type in {"getter", "setter"}:
                body = next(
                    (c for c in _named_children(child) if c.type == "function_body"),
                    None,
                )
                if body is not None:
                    accessor = "get" if child.type == "getter" else "set"
                    increments = _score_body(body, None)
                    reports.append(
                        FunctionReport(
                            path=path,
                            name=_qualify(scope, f"{prop_name}.{accessor}"),
                            line=_node_line(child),
                            complexity=sum(inc.total for inc in increments),
                            increments=increments,
                        )
                    )
        return

    if node_type == "secondary_constructor":
        body = next((c for c in _named_children(node) if c.type == "block"), None)
        increments = _score_body(body, None)
        reports.append(
            FunctionReport(
                path=path,
                name=_qualify(scope, "<init>"),
                line=_node_line(node),
                complexity=sum(inc.total for inc in increments),
                increments=increments,
            )
        )
        return

    if node_type == "anonymous_initializer":
        body = next((c for c in _named_children(node) if c.type == "block"), None)
        increments = _score_body(body, None)
        reports.append(
            FunctionReport(
                path=path,
                name=_qualify(scope, "init"),
                line=_node_line(node),
                complexity=sum(inc.total for inc in increments),
                increments=increments,
            )
        )
        return

    for child in _named_children(node):
        _collect_from_node(child, path, scope, reports)


def analyze_source(source: bytes, path: str = "<memory>") -> list[FunctionReport]:
    parser = tree_sitter.Parser(_LANGUAGE)
    tree = parser.parse(source)
    reports: list[FunctionReport] = []
    _collect_from_node(tree.root_node, path, (), reports)
    return reports


def analyze_paths(paths: list[Path], suffixes: tuple[str, ...]) -> list[FunctionReport]:
    reports: list[FunctionReport] = []
    for root in paths:
        for file_path in walk(root, suffixes):
            reports.extend(analyze_source(file_path.read_bytes(), str(file_path)))
    return reports


def _format_explain(report: FunctionReport) -> list[str]:
    lines: list[str] = []
    for inc in report.increments:
        penalty = f" (+{inc.base} + {inc.nesting} nesting)" if inc.nesting else f" (+{inc.base})"
        lines.append(f"    L{inc.line}: +{inc.total} {inc.reason}{penalty}")
    return lines


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(
        description="Report Kotlin functions exceeding the Sonar Cognitive Complexity threshold."
    )
    parser.add_argument(
        "paths",
        nargs="*",
        type=Path,
        default=[Path(".")],
        help="files or directories to scan (default: current directory)",
    )
    parser.add_argument(
        "--max-complexity",
        type=int,
        default=DEFAULT_MAX_COMPLEXITY,
        help=f"maximum cognitive complexity allowed (default: {DEFAULT_MAX_COMPLEXITY})",
    )
    parser.add_argument(
        "--suffixes",
        default=",".join(DEFAULT_SUFFIXES),
        help=f"comma separated file suffixes to scan (default: {','.join(DEFAULT_SUFFIXES)})",
    )
    parser.add_argument(
        "--all",
        action="store_true",
        help="report every analyzed function, not only those exceeding --max-complexity",
    )
    parser.add_argument(
        "--explain",
        action="store_true",
        help="print line-by-line complexity increments for each reported function",
    )
    parser.add_argument(
        "--json",
        action="store_true",
        dest="json_output",
        help="emit machine-readable JSON output",
    )
    parser.add_argument(
        "--no-fail",
        action="store_true",
        help="always exit with 0, even when violations are found",
    )
    arguments = parser.parse_args(argv)

    suffixes = tuple(suffix.strip() for suffix in arguments.suffixes.split(",") if suffix.strip())
    reports = analyze_paths(arguments.paths, suffixes)
    violations = [r for r in reports if r.complexity > arguments.max_complexity]
    shown = reports if arguments.all else violations

    if arguments.json_output:
        payload = {
            "maxComplexity": arguments.max_complexity,
            "totalFunctions": len(reports),
            "violationCount": len(violations),
            "functions": [
                {
                    "path": r.path,
                    "name": r.name,
                    "line": r.line,
                    "complexity": r.complexity,
                    "exceedsLimit": r.complexity > arguments.max_complexity,
                    "increments": [
                        {**asdict(inc), "total": inc.total} for inc in r.increments
                    ],
                }
                for r in shown
            ],
        }
        print(json.dumps(payload, indent=2))
    else:
        for report in shown:
            status = "OVER" if report.complexity > arguments.max_complexity else "OK"
            print(
                f"{report.path}:{report.line}: {report.name} = {report.complexity} "
                f"[{status}, limit {arguments.max_complexity}]"
            )
            if arguments.explain:
                for detail in _format_explain(report):
                    print(detail)

        print(
            f"\n{len(violations)} function(s) over cognitive complexity {arguments.max_complexity} "
            f"(out of {len(reports)} analyzed)."
        )

    if violations and not arguments.no_fail:
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
