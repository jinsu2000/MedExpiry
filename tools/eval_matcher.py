#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""
药名匹配回归验证：用 Python 复现 DrugNameMatcher 的算法（包含
bigram 倒排预筛选），对典型 OCR 输入检查候选质量。

扩充词库后跑一遍，确认不会引入误报或漏掉常见药。

用法：
  python tools/eval_matcher.py
"""

import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DICT_FILE = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "drug_names.txt")

THRESHOLD = 0.42

NOISE_RE = re.compile(r"[^一-龥A-Za-z0-9]")


def normalize(s: str) -> str:
    return NOISE_RE.sub("", s.strip())


def windowed(s: str):
    return [s[i:i + 2] for i in range(len(s) - 1)]


def dice(a, b: str) -> float:
    if not a or len(b) < 2:
        return 0.0
    bl = windowed(b)
    counts = {}
    for g in bl:
        counts[g] = counts.get(g, 0) + 1
    inter = 0
    for g in a:
        c = counts.get(g, 0)
        if c > 0:
            inter += 1
            counts[g] = c - 1
    return 2.0 * inter / (len(a) + len(bl))


def score_pair(a: str, b: str) -> float:
    if a == b:
        return 1.0
    long_s, short_s = (a, b) if len(a) >= len(b) else (b, a)
    if short_s in long_s:
        return 0.80 + 0.19 * (len(short_s) / len(long_s))
    return dice(windowed(a), b)


def match(lines, norm, bigram_sets, limit=8):
    cleaned = [normalize(x) for x in lines]
    cleaned = [c for c in cleaned if len(c) >= 2]
    if not cleaned:
        return []
    hits = [0] * len(norm)
    for line in cleaned:
        for g in set(windowed(line)):
            for i in _inverted.get(g, ()):
                hits[i] += 1
    out = []
    for i, shared in enumerate(hits):
        if shared <= 0:
            continue
        need = max(2, int(len(bigram_sets[i]) * 0.34))
        if shared < need:
            continue
        best = 0.0
        for line in cleaned:
            best = max(best, score_pair(norm[i], line))
        if best >= THRESHOLD:
            out.append((_display[i], best))
    return sorted(out, key=lambda t: -t[1])[:limit]


def build(dict_list):
    global _display, _norm, _bigram_sets, _inverted
    _display, _norm, _bigram_sets = [], [], []
    for d in dict_list:
        n = normalize(d)
        if len(n) < 2:
            continue
        _display.append(d)
        _norm.append(n)
        _bigram_sets.append(set(windowed(n)))
    tmp = {}
    for i, bs in enumerate(_bigram_sets):
        for g in bs:
            tmp.setdefault(g, []).append(i)
    _inverted = {g: v for g, v in tmp.items()}


# 典型 OCR 输入 -> 期望能出现在候选里的关键词
CASES = [
    (["阿莫西林胶囊", "0.25g", "华北制药集团"], "阿莫西林胶囊"),
    (["布洛芬缓释胶囊", "0.3g", "中美天津史克"], "布洛芬缓释胶囊"),
    (["感冒灵颗粒", "10g*9袋"], "感冒灵颗粒"),
    (["阿莫西林胶襄", "0.25g"], "阿莫西林胶囊"),      # OCR 错字
    (["连花清瘟胶囊", "0.35g*24粒"], "连花清瘟胶囊"),
    (["蒙脱石散", "3g"], "蒙脱石散"),
    (["维生素C片", "100mg"], "维生素C片"),
    (["Paracetamol", "500mg", "Tablets"], "Paracetamol"),
    (["Ibuprofen", "Sustained Release Capsules"], "Ibuprofen"),
]


def main():
    if not os.path.exists(DICT_FILE):
        print(f"[error] dict not found: {DICT_FILE}")
        return 1
    with open(DICT_FILE, "r", encoding="utf-8") as f:
        dict_list = [l.strip() for l in f if l.strip()]
    build(dict_list)
    print(f"dictionary entries: {len(dict_list)}\n")

    passed = 0
    for lines, expect in CASES:
        res = match(lines, _norm, _bigram_sets)
        values = [v for v, _ in res]
        hit = any(expect.lower() in v.lower() or v.lower() in expect.lower() for v in values)
        passed += 1 if hit else 0
        flag = "PASS" if hit else "FAIL"
        top = ", ".join(f"{v}({s:.2f})" for v, s in res[:4]) or "(none)"
        print(f"[{flag}] expect~{expect!r}")
        print(f"       lines={lines}")
        print(f"       top  = {top}\n")

    print("=" * 56)
    print(f"  {passed}/{len(CASES)} cases hit expected drug name")
    print("=" * 56)
    return 0 if passed == len(CASES) else 2


if __name__ == "__main__":
    sys.exit(main())
