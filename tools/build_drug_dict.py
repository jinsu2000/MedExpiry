#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""
把 tools/drug_dict_sources/ 下的分类药名源合并成 App 使用的词典资源。

输出：app/src/main/assets/drug_names.txt  （一行一个药名，UTF-8，去空行）

处理流程：
  1. 读取所有 *.txt 源文件（跳过 # 开头的注释与空行）
  2. 逐条清洗：去空白、全角空格归一
  3. 噪声过滤：纯数字、过短/过长、非药名黑名单、非法字符
  4. 对含 "extra" 的外部抓取源额外做剂型后缀校验（外部语料噪声大）
  5. 中文按拼音排序、英文按字母排序，输出

用法：
  python tools/build_drug_dict.py
"""

import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC_DIR = os.path.join(REPO_ROOT, "tools", "drug_dict_sources")
OUT_FILE = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "drug_names.txt")

# 允许的字符集：中日韩汉字、字母、数字、常见药名符号
VALID_PATTERN = re.compile(r"^[A-Za-z0-9\u4e00-\u9fa5\u3040-\u30ff\s\-·()（）+、/.']+$")

# 非药名噪声黑名单
NOISE = {
    # 医疗器械 / 耗材
    "纱布", "绷带", "体温计", "血压计", "血糖仪", "注射器", "输液器",
    "酒精棉片", "碘伏棉签", "棉签", "棉球", "医用胶带", "口罩", "一次性口罩",
    "导尿管", "输液针", "针头", "药棉", "无菌敷贴", "敷贴", "敷料",
    "一次性使用导尿管", "一次性使用静脉输液针", "一次性输液器",
    # 通用剂型词（不是具体药名）
    "胶囊", "咀嚼", "药丸", "药膏", "薄片", "涂片", "糖丸", "空心胶囊",
    "软胶囊", "维生素片", "含氟牙膏", "血栓", "一次性", "一元论",
    "一级预防", "一期愈合", "一期缝合", "一级亲属", "一过性脑缺血",
    "一年生植物", "一致性", "一期梅毒",
    "软胶囊剂", "胶囊剂", "片剂", "颗粒剂", "丸剂", "散剂", "膏剂", "油剂",
    "粉剂", "乳膏剂", "凝胶剂", "溶液剂", "注射剂", "气雾剂", "喷雾剂",
    "滴眼剂", "滴耳剂", "滴鼻剂", "贴剂", "栓剂", "合剂", "酊剂", "冲剂",
    "洗剂", "搽剂", "涂剂", "膜剂", "擦剂", "吸入剂", "泡腾剂",
}

# 剂型后缀：用于校验外部抓取语料是否像“完整药名”
DOSAGE_SUFFIX = (
    "片", "胶囊", "颗粒", "丸", "散", "膏", "丹", "茶", "酒", "酊",
    "口服液", "口服溶液", "注射液", "注射剂", "粉针", "糖浆", "合剂",
    "滴眼液", "滴耳液", "滴鼻液", "滴剂", "气雾剂", "喷雾剂", "吸入剂",
    "雾化液", "栓", "贴", "贴膏", "贴片", "巴布膏", "凝胶", "乳胶",
    "乳膏", "霜", "溶液", "洗剂", "搽剂", "混悬液", "干混悬剂", "泡腾片",
    "分散片", "缓释片", "控释片", "肠溶片", "咀嚼片", "含片", "胶囊剂",
    "片剂", "粉剂", "散剂", "膏剂", "油剂", "颗粒剂", "丸剂", "浓缩丸",
    "水丸", "蜜丸", "滴丸", "微丸", "冲剂", "喷剂", "涂剂", "膜剂", "擦剂",
)


# 括号内的补充说明，如 "Tolvaptan (kidney disease)"、"Abdala (vaccine)"
BRACKET = re.compile(r"\s*[（(][^（()）]*[）)]\s*")


def normalize(line: str) -> str:
    """清洗单条词条：去空白、去括号补充说明。"""
    s = line.strip().lstrip("\ufeff")
    s = s.replace("\u3000", " ").replace("\xa0", " ")
    s = BRACKET.sub(" ", s)          # 去掉括号说明，保留主体药名
    s = re.sub(r"\s+", " ", s).strip()
    return s


def is_noise(name: str) -> bool:
    if name in NOISE:
        return True
    if re.fullmatch(r"[\d\s\-()./]+", name):  # 纯数字/符号
        return True
    if not VALID_PATTERN.match(name):
        return False
    return False


def has_dosage_suffix(name: str) -> bool:
    return any(name.endswith(s) for s in DOSAGE_SUFFIX)


def main():
    if not os.path.isdir(SRC_DIR):
        print(f"[error] source dir not found: {SRC_DIR}")
        return 1

    files = sorted(f for f in os.listdir(SRC_DIR) if f.endswith(".txt"))
    if not files:
        print(f"[error] no source .txt in {SRC_DIR}")
        return 1

    collected = {}      # 去重键(lower) -> 原始写法
    stats = {}
    rejected_extra = 0

    for fname in files:
        path = os.path.join(SRC_DIR, fname)
        strict = "extra" in fname.lower()   # 外部语料走严格模式
        kept = 0
        with open(path, "r", encoding="utf-8", errors="ignore") as f:
            for line in f:
                raw = line.rstrip("\n")
                if not raw.strip() or raw.lstrip().startswith("#"):
                    continue
                name = normalize(raw)
                if len(name) < 2 or len(name) > 30:
                    continue
                if is_noise(name):
                    continue
                if strict:
                    # 外部语料：必须像完整药名（带剂型后缀）且长度足够
                    if len(name) < 4 or not has_dosage_suffix(name):
                        rejected_extra += 1
                        continue
                key = name.lower()
                if key not in collected:
                    collected[key] = name
                    kept += 1
        stats[fname] = kept

    # 排序：含中文的按拼音，其余按字母
    try:
        from pypinyin import lazy_pinyin
        def sort_key(n):
            return (0, lazy_pinyin(n)) if re.search(r"[\u4e00-\u9fa5]", n) else (1, n.lower())
        names = sorted(collected.values(), key=lambda n: (sort_key(n)[0], tuple(str(x) for x in sort_key(n)[1])))
    except Exception:
        names = sorted(collected.values(), key=lambda n: n.lower())

    os.makedirs(os.path.dirname(OUT_FILE), exist_ok=True)
    with open(OUT_FILE, "w", encoding="utf-8", newline="\n") as f:
        for n in names:
            f.write(n + "\n")

    print("=" * 56)
    for k, v in stats.items():
        print(f"  {k:<48} {v:>6}")
    print("-" * 56)
    print(f"  {'TOTAL (deduplicated)':<48} {len(names):>6}")
    if rejected_extra:
        print(f"  (external corpus rejected: {rejected_extra})")
    print("=" * 56)
    print(f"output -> {OUT_FILE}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
