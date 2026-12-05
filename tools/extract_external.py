#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""
从公开英文药品词库 CSV 中提取药名（通用名 + 商品名同义词）。

输入（下载到 .tooling/drugdict/ 下，不入仓库）：
  - medlineplus.csv     MedlinePlus 药品词典  (列: ID, Common name, Synonyms)
  - wikipedia_drugs.csv Wikipedia 药品名      (列: link, Common name, Synonyms)
  - thuocl_medical.txt  清华 THUOCL 医学词库   (格式: 词<TAB>词频)

输出：
  - tools/drug_dict_sources/en_drug_names.txt   英文药名（去重、清洗后）
  - tools/drug_dict_sources/cn_tcm_extra.txt    清华词库中抽取的中文药名候选

用法：
  python tools/extract_en.py
"""

import csv
import html
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC_DIR = os.path.join(REPO_ROOT, ".tooling", "drugdict")
OUT_DIR = os.path.join(REPO_ROOT, "tools", "drug_dict_sources")

# 英文药名允许的字符：字母数字、空格、连字符、括号、斜杠、逗号、点
EN_PATTERN = re.compile(r"^[A-Za-z][A-Za-z0-9\s\-()/.,']{2,39}$")

# 非药名噪声：过短缩写、纯数字、常见英文词，避免 OCR 后误报
EN_STOPWORDS = {
    "the", "and", "for", "with", "tablet", "tablets", "capsule", "capsules",
    "injection", "injections", "oral", "solution", "suspension", "cream",
    "ointment", "gel", "drops", "spray", "patch", "film", "syrup", "powder",
    "use", "uses", "side", "effects", "drug", "drugs", "medicine", "medicines",
    "brand", "generic", "dose", "dosage", "adult", "child", "children", "new",
    "info", "information", "what", "how", "why", "take", "taking", "before",
    "after", "may", "can", "not", "you", "your", "are", "this", "that",
    "cold", "flu", "fever", "pain", "headache", "cough", "allergy", "heart",
    "blood", "pressure", "sugar", "acid", "skin", "eye", "ear", "nose",
    "each", "mg", "ml", "unit", "units", "plus", "extra", "max", "ultra",
}

# 中文非药名噪声（清华词库里混着的通用医学词/生活词）
CN_STOPWORDS = {
    "精神", "医院", "检查", "死亡", "恢复", "意识", "医疗", "治疗", "卫生",
    "患者", "检测", "接触", "监测", "应急", "缓解", "疾病", "症状", "诊断",
    "预防", "传染", "流行", "污染", "环境", "健康", "护理", "康复", "手术",
    "麻醉", "消毒", "隔离", "防护", "疫苗", "门诊", "急诊", "住院", "出院",
    "医生", "护士", "病人", "药物", "药品", "用药", "剂量", "副作用",
    "胶囊", "咀嚼", "血栓", "药膏", "药丸", "薄片", "涂片", "冰片", "创可贴",
    "含氟牙膏", "糖丸", "维生素片", "空心胶囊", "软胶囊", "注射", "输液",
    "中医", "西医", "临床", "实验", "研究", "数据", "报告", "结果", "方法",
    "生理", "病理", "免疫", "细胞", "组织", "器官", "血液", "尿液", "粪便",
}


def clean_text(s: str) -> str:
    """去掉 HTML 实体、wiki 引用模板和多余空白。"""
    if not s:
        return ""
    s = html.unescape(s)
    # 去掉 <ref>...</ref> 与 {{...}} 模板
    s = re.sub(r"<ref[^>]*>.*?</ref>", " ", s, flags=re.S | re.I)
    s = re.sub(r"<ref[^>]*/>", " ", s, flags=re.I)
    s = re.sub(r"\{\{[^}]*\}\}", " ", s)
    s = re.sub(r"<[^>]+>", " ", s)
    s = s.replace("\u00a0", " ")
    s = re.sub(r"\s+", " ", s).strip()
    return s


def is_valid_en(name: str) -> bool:
    if not name:
        return False
    if len(name) < 3 or len(name) > 40:
        return False
    if not EN_PATTERN.match(name):
        return False
    if name.lower() in EN_STOPWORDS:
        return False
    # 去掉纯数字或数字占比过高的条目
    letters = sum(1 for c in name if c.isalpha())
    if letters < 3:
        return False
    return True


def is_valid_cn(name: str) -> bool:
    if not name:
        return False
    if len(name) < 2 or len(name) > 15:
        return False
    # 只要中文、英文、数字与少量符号
    if not re.match(r"^[\u4e00-\u9fa5A-Za-z0-9·\-()]+$", name):
        return False
    if name in CN_STOPWORDS:
        return False
    # 必须含中文
    if not re.search(r"[\u4e00-\u9fa5]", name):
        return False
    return True


def extract_from_csv(path: str, out_en: set):
    """读取药品词典 CSV，抽 Common name 与 Synonyms。"""
    if not os.path.exists(path):
        print(f"[skip] not found: {path}")
        return 0
    cnt = 0
    with open(path, "r", encoding="utf-8", errors="ignore") as f:
        reader = csv.DictReader(f)
        for row in reader:
            for col in ("Common name", "Synonyms"):
                raw = row.get(col) or ""
                # Synonyms 用 | 分隔；Common name 只有一个
                parts = raw.split("|") if col == "Synonyms" else [raw]
                for p in parts:
                    name = clean_text(p)
                    if is_valid_en(name):
                        out_en.add(name)
                        cnt += 1
    print(f"[ok] {os.path.basename(path)} -> {cnt} entries")
    return cnt


def extract_thuocl(path: str, out_cn: set):
    """从清华医学词库抽取中文候选药名。"""
    if not os.path.exists(path):
        print(f"[skip] not found: {path}")
        return 0
    cnt = 0
    with open(path, "r", encoding="utf-8", errors="ignore") as f:
        for line in f:
            word = line.split("\t")[0].strip()
            word = word.lstrip("\ufeff")
            if is_valid_cn(word):
                out_cn.add(word)
                cnt += 1
    print(f"[ok] {os.path.basename(path)} -> {cnt} candidates")
    return cnt


def main():
    os.makedirs(OUT_DIR, exist_ok=True)

    en_names = set()
    extract_from_csv(os.path.join(SRC_DIR, "medlineplus.csv"), en_names)
    extract_from_csv(os.path.join(SRC_DIR, "wikipedia_drugs.csv"), en_names)

    cn_names = set()
    extract_thuocl(os.path.join(SRC_DIR, "thuocl_medical.txt"), cn_names)

    # 英文去重（忽略大小写），保留首次出现的原始写法
    seen = {}
    for n in sorted(en_names):
        key = n.lower()
        if key not in seen:
            seen[key] = n
    en_final = [seen[k] for k in sorted(seen.keys())]

    with open(os.path.join(OUT_DIR, "en_drug_names.txt"), "w", encoding="utf-8") as f:
        for n in en_final:
            f.write(n + "\n")

    with open(os.path.join(OUT_DIR, "cn_tcm_extra.txt"), "w", encoding="utf-8") as f:
        for n in sorted(cn_names):
            f.write(n + "\n")

    print("=" * 50)
    print(f"en_drug_names.txt : {len(en_final)}")
    print(f"cn_tcm_extra.txt  : {len(cn_names)}")
    print(f"output -> {OUT_DIR}")


if __name__ == "__main__":
    sys.exit(main())
