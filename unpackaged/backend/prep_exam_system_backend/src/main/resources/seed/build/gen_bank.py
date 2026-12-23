# -*- coding: utf-8 -*-
"""河北专升本 2026 版题库生成器
输入：build/01-zz.json ~ 04-it.json（人工精编题）+ content_a.py / content_b.py（知识点表述与词汇/专业对照）+ 参数化模板
输出：seed-data.json（含 subjects / majors / papers）、db/01 与 db/02 的题库数据段
用法：python gen_bank.py
"""
import copy
import io
import json
import os
import random
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
BUILD = HERE
SEED_DIR = os.path.dirname(HERE)
ROOT = os.path.abspath(os.path.join(HERE, '..', '..', '..', '..', '..', '..', '..', '..'))  # prep-exam-system 根目录
sys.path.insert(0, HERE)
from content_a import CONTENT_A  # noqa: E402
from content_b import CONTENT_B, VOCAB, MAJORS  # noqa: E402


def load_json(name):
    with io.open(os.path.join(BUILD, name), encoding='utf-8') as f:
        return json.load(f)


def opt_letters():
    return ['A', 'B', 'C', 'D']


def mk_choice(stem, option_texts, correct_idx, analysis, tags, source, difficulty, kpId):
    opts = [f"{opt_letters()[i]}. {t}" for i, t in enumerate(option_texts)]
    return {"kpId": kpId, "type": 1, "difficulty": difficulty, "stem": stem, "options": opts,
            "answer": opt_letters()[correct_idx], "analysis": analysis, "tags": tags, "source": source, "_texts": option_texts}


def mk_multi(stem, pairs, analysis, tags, source, difficulty, kpId):
    # pairs: list of (text, is_true) already ordered
    opts = [f"{opt_letters()[i]}. {t}" for i, (t, _) in enumerate(pairs)]
    ans = ''.join(opt_letters()[i] for i, (_, t) in enumerate(pairs) if t)
    return {"kpId": kpId, "type": 2, "difficulty": difficulty, "stem": stem, "options": opts,
            "answer": ans, "analysis": analysis, "tags": tags, "source": source, "_texts": [t for t, _ in pairs]}


def mk_fill(stem, answer, analysis, tags, source, difficulty, kpId):
    return {"kpId": kpId, "type": 4, "difficulty": difficulty, "stem": stem, "options": [],
            "answer": answer, "analysis": analysis, "tags": tags, "source": source}


def mk_judge(stem, is_true, analysis, tags, source, kpId):
    return {"kpId": kpId, "type": 3, "difficulty": 1, "stem": stem, "options": [],
            "answer": "A" if is_true else "B", "analysis": analysis, "tags": tags, "source": source}


def parse_stmt(s):
    truth = s[0] == '+'
    body = s[1:]
    kw = None
    if '||' in body:
        body, kw = body.split('||', 1)
    return body.strip(), truth, (kw.strip() if kw else None)


# ------------------------------------------------------------------ 语句型生成器（人文/专业理论科目）

def gen_statement_subject(meta):
    sid = meta['id']
    name = meta['name']
    source = f"2026 河北专升本《{name}》考试说明·仿真练习"
    rng = random.Random(20260101 + sid)

    # 1) 预处理：章节知识点 + 全科表述池（真题型：单选为主，多选/判断/填空搭配）
    prepped = []
    all_truths, all_falses = [], []
    for ci, ch in enumerate(meta['chapters'], start=1):
        ch_id = sid * 100 + ci
        kps = []
        stmts = []
        for ki, kp in enumerate(ch['knowledgePoints'], start=1):
            kp_id = sid * 1000 + ci * 100 + ki
            kps.append({'id': kp_id, 'name': kp['name'], 'description': kp['description']})
            for st in kp['statements']:
                text, truth, kw = parse_stmt(st)
                stmts.append((kp_id, kp['name'], text, truth, kw))
        prepped.append((ci, ch, ch_id, kps, stmts))
        for (kp_id, kp_name, text, truth, kw) in stmts:
            (all_truths if truth else all_falses).append((kp_id, kp_name, text))

    qno = 0
    used_stems = set()
    used_anchor = set()
    chapters_out = []

    def next_id():
        nonlocal qno
        qno += 1
        return sid * 10000 + qno

    for (ci, ch, ch_id, kps, stmts) in prepped:
        truths = [x for x in stmts if x[3]]
        falses = [x for x in stmts if not x[3]]
        questions = []

        # 2) 判断题：每章最多 4 道（2 真 + 2 假）
        for (kp_id, kp_name, text, truth, kw) in (truths[:2] + falses[:2]):
            analysis = (f"表述正确，符合「{kp_name}」的考点内容。" if truth
                        else f"表述错误，与「{kp_name}」的考点表述相反，复习时请对照教材。")
            q = mk_judge(text, truth, analysis, [ch['name'], kp_name], source, kp_id)
            q['id'] = next_id()
            questions.append(q)
            used_stems.add(text)

        # 3) 填空题：带关键词的正确表述
        for (kp_id, kp_name, text, truth, kw) in truths:
            if kw and kw in text:
                stem = text.replace(kw, "______") + "（横线处填写关键词）"
                if stem in used_stems:
                    continue
                analysis = f"原句：{text}。关键词为「{kw}」，属于「{kp_name}」的核心考点。"
                q = mk_fill(stem, kw, analysis, [ch['name'], kp_name], source, 2, kp_id)
                q['id'] = next_id()
                questions.append(q)
                used_stems.add(stem)

        # 4) 单选题：每章最多 5 道（本章锚点 + 全科干扰项池，避免每题都依赖本章少量表述）
        made_sc = 0
        for anchor in list(truths) + list(falses):
            if made_sc >= 5:
                break
            kp_id, kp_name, text, truth, _kw = anchor
            if text in used_anchor:
                continue
            if truth:
                pool = [x for x in all_falses if x[2] != text]
                if len(pool) < 3:
                    continue
                picks = rng.sample(pool, 3)
                items = [(text, True)] + [(p[2], False) for p in picks]
                ask = "正确的是"
                analysis = f"「{text}」表述正确（{kp_name}）；其余三项均与对应考点表述不符。"
            else:
                pool = [x for x in all_truths if x[2] != text]
                if len(pool) < 3:
                    continue
                picks = rng.sample(pool, 3)
                items = [(text, False)] + [(p[2], True) for p in picks]
                ask = "错误的是"
                analysis = f"「{text}」表述错误（{kp_name}）；其余三项均为正确表述。"
            order = [0, 1, 2, 3]
            rng.shuffle(order)
            texts = [items[i][0] for i in order]
            cidx = order.index(0)
            stem = f"根据「{kp_name}」的知识点，下列说法{ask}（ ）。"
            if stem in used_stems:
                continue
            q = mk_choice(stem, texts, cidx, analysis, [ch['name'], kp_name], source, 2, kp_id)
            q['id'] = next_id()
            questions.append(q)
            used_stems.add(stem)
            used_anchor.add(text)
            made_sc += 1

        # 5) 多选题：每章最多 2 道（全科正确项 + 干扰项混合，答案 2~3 项）
        made_mc = 0
        for anchor in truths + falses:
            if made_mc >= 2:
                break
            kp_id, kp_name, text, truth, _kw = anchor
            stem = f"关于「{kp_name}」及相关内容，下列说法正确的有（ ）。"
            if stem in used_stems:
                continue
            tpool = [x for x in all_truths if x[2] != text]
            fpool = [x for x in all_falses if x[2] != text]
            if len(tpool) < 2 or not fpool:
                continue
            tsel = rng.sample(tpool, 2)
            fsel = rng.sample(fpool, 1)
            if truth:
                items = [(text, True)] + [(t[2], True) for t in tsel] + [(f[2], False) for f in fsel]
            else:
                items = [(text, False)] + [(t[2], True) for t in tsel] + [(f[2], False) for f in fsel]
            items = items[:4]
            rng.shuffle(items)
            right_cnt = sum(1 for _, t in items if t)
            if right_cnt < 2:
                continue
            ans_letters = ''.join(opt_letters()[i] for i, (_, t) in enumerate(items) if t)
            analysis = f"正确选项共 {right_cnt} 项：{ans_letters}；其余选项表述有误。"
            q = mk_multi(stem, items, analysis, [ch['name'], kp_name], source, 3, kp_id)
            q['id'] = next_id()
            questions.append(q)
            used_stems.add(stem)
            made_mc += 1

        chapters_out.append({"id": ch_id, "name": ch['name'], "description": ch['description'],
                             "knowledgePoints": kps, "questions": questions})

    return {"id": sid, "name": name, "code": meta['code'], "description": meta['description'],
            "color": meta['color'], "chapters": chapters_out}


# ------------------------------------------------------------------ 数学模板生成器

def gen_math_questions(subject_name, chapter_key, kp_ids, rng, start_no, sid, source):
    """chapter_key: 'limit' | 'deriv' | 'integral' | 'vector' | 'multivar' | 'double' | 'series' | 'ode' | 'linear'
    返回 (questions, next_no)"""
    qs = []
    n = start_no

    def add(q):
        nonlocal n
        n += 1
        q['id'] = sid * 10000 + n
        qs.append(q)

    def fracs(x):
        return str(x)

    if chapter_key == 'limit':
        for _ in range(5):
            a = rng.randint(2, 9)
            ans = 2 * a
            opts = [str(ans), str(a), str(ans + 1), str(ans - 1)]
            idx = 0
            rng.shuffle(opts)
            idx = opts.index(str(ans))
            add(mk_choice(f"极限 lim(x→{a}) (x²-{a*a})/(x-{a}) 的值为（ ）。", opts, idx,
                          f"分子因式分解为 (x-{a})(x+{a})，约去 (x-{a}) 后得 x+{a}，代入 x={a} 得 2×{a}={ans}。",
                          ['极限', '函数极限'], source, 2, kp_ids[0]))
        k = rng.randint(2, 5)
        opts = [f"e^{k}", 'e', str(k), '1']
        rng.shuffle(opts)
        add(mk_choice("极限 lim(x→0) (1+{0}x)^(1/x) 的值为（ ）。".format(k), opts, opts.index(f"e^{k}"),
                      f"由第二个重要极限 lim(u→0)(1+u)^(1/u)=e，令 u={k}x，得 (1+{k}x)^(1/x)→e^{k}。",
                      ['极限', '重要极限'], source, 2, kp_ids[0]))
        for _ in range(4):
            a = rng.randint(2, 6)
            add(mk_fill(f"若函数 f(x) = (x²-{a*a})/(x-{a}) 在 x = {a} 处连续，则 f({a}) = ______。", str(2 * a),
                        f"当 x≠{a} 时 f(x)=x+{a}，故 lim(x→{a})f(x)={2*a}；由连续的定义 f({a})={2*a}。",
                        ['连续', '极限'], source, 2, kp_ids[1]))
    elif chapter_key == 'deriv':
        for _ in range(5):
            a = rng.randint(1, 4)
            nn = rng.randint(2, 4)
            b = rng.randint(1, 6)
            x0 = rng.randint(1, 3)
            val = a * nn * x0 ** (nn - 1) + b
            add(mk_fill(f"设 y = {a}x^{nn} + {b}x，则 y′ 在 x = {x0} 处的值为 ______。", str(val),
                        f"y′ = {a*nn}x^{nn-1} + {b}，代入 x={x0} 得 y′({x0}) = {val}。",
                        ['导数', '求导'], source, 2, kp_ids[0]))
        for _ in range(2):
            k = rng.randint(2, 5)
            add(mk_fill(f"设 y = e^({k}x)，则 y′ 在 x = 0 处的值为 ______。", str(k),
                        f"由复合函数求导 y′ = {k}e^({k}x)，代入 x=0 得 y′(0) = {k}。",
                        ['导数', '复合函数求导'], source, 2, kp_ids[0]))
        for _ in range(2):
            x0 = rng.randint(2, 6)
            add(mk_fill(f"曲线 y = x² 在点 ({x0}, {x0*x0}) 处的切线斜率为 ______。", str(2 * x0),
                        f"y′ = 2x，切线斜率 k = y′({x0}) = {2*x0}。",
                        ['导数的几何意义', '切线'], source, 1, kp_ids[0]))
        for _ in range(2):
            a = rng.randint(1, 3)
            p = rng.randint(1, 4)
            q = p + rng.randint(1, 3)
            opts = [f"{p} 和 {q}", f"{-p} 和 {-q}", f"{p} 和 {-q}", f"{q} 和 {q+1}"]
            rng.shuffle(opts)
            add(mk_choice(f"微分方程 y″ - {p+q}y′ + {p*q}y = 0 的特征根为（ ）。", opts, opts.index(f"{p} 和 {q}"),
                          f"特征方程 r² - {p+q}r + {p*q} = 0，即 (r-{p})(r-{q}) = 0，特征根为 r₁={p}，r₂={q}。",
                          ['微分方程', '特征方程'], source, 2, kp_ids[1]))
    elif chapter_key == 'integral':
        for _ in range(5):
            m = rng.randint(2, 5)
            c = rng.randint(1, 6)
            val = m * m + c * m
            add(mk_fill(f"定积分 ∫₀^{m} (2x + {c}) dx = ______。", str(val),
                        f"∫₀^{m}(2x+{c})dx = [x² + {c}x]₀^{m} = {m}² + {c}×{m} = {val}。",
                        ['定积分', '牛顿-莱布尼茨公式'], source, 1, kp_ids[0]))
        for _ in range(2):
            nn = rng.randint(1, 3)
            ans = f"1/{nn+1}"
            add(mk_fill(f"定积分 ∫₀¹ x^{nn} dx = ______（用分数表示）。", ans,
                        f"∫₀¹ x^{nn} dx = [x^{nn+1}/{nn+1}]₀¹ = 1/{nn+1}。",
                        ['定积分', '幂函数积分'], source, 2, kp_ids[0]))
        for _ in range(2):
            m = rng.choice([3, 6])
            val = m ** 3 // 3
            add(mk_fill(f"由曲线 y = x²、直线 x = {m} 及 x 轴围成的平面图形面积为 ______。", str(val),
                        f"S = ∫₀^{m} x² dx = [x³/3]₀^{m} = {m}³/3 = {val}。",
                        ['定积分应用', '面积'], source, 2, kp_ids[1]))
        m = rng.choice([2, 3])
        add(mk_fill(f"曲线 y = x² 与直线 x = 0、x = {m} 及 x 轴围成的图形绕 x 轴旋转一周，旋转体体积 V = ______（结果保留 π）。",
                    "π*{0}/5".format(m ** 5) if m == 2 else "243π/5|243pi/5",
                    f"V = π∫₀^{m} (x²)² dx = π[x⁵/5]₀^{m} = {m}⁵π/5。",
                    ['定积分应用', '旋转体体积'], source, 2, kp_ids[1]))
        if m == 2:
            qs[-1]['answer'] = "32π/5|32pi/5"
            qs[-1]['analysis'] = "V = π∫₀² (x²)² dx = π[x⁵/5]₀² = 32π/5。"
    elif chapter_key == 'vector':
        for _ in range(2):
            a = (rng.randint(1, 4), rng.randint(-3, 4), rng.randint(1, 4))
            b = (rng.randint(-3, 4), rng.randint(1, 4), rng.randint(-3, 3))
            val = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
            add(mk_fill(f"已知向量 a = ({a[0]}, {a[1]}, {a[2]})，b = ({b[0]}, {b[1]}, {b[2]})，则 a·b = ______。", str(val),
                        f"数量积 a·b = {a[0]}×{b[0]} + ({a[1]})×{b[1]} + ({a[2]})×{b[2]} = {val}。",
                        ['向量', '数量积'], source, 1, kp_ids[0]))
        for _ in range(2):
            A, B, C = rng.randint(1, 4), rng.randint(-3, 3) or 1, rng.randint(1, 4)
            D = rng.randint(-6, 6)
            stem = f"平面 {A}x {'+' if B > 0 else '-'} {abs(B)}y + {C}z {'+' if D >= 0 else '-'} {abs(D)} = 0 的一个法向量是（ ）。"
            correct = f"({A}, {B}, {C})"
            opts = [correct, f"({A}, {-B}, {C})", f"({A}, {B}, {-C})", f"({A}, {B}, {D})"]
            if len(set(opts)) < 4:
                continue
            rng.shuffle(opts)
            add(mk_choice(stem, opts, opts.index(correct),
                          f"平面 Ax+By+Cz+D=0 的法向量为 (A,B,C)，故为 ({A}, {B}, {C})。",
                          ['空间解析几何', '平面方程'], source, 1, kp_ids[0]))
        a = (rng.randint(1, 3), rng.randint(1, 3), rng.randint(1, 3))
        add(mk_fill(f"向量 a = ({a[0]}, {a[1]}, {a[2]}) 的模 |a| = ______。", f"√{a[0]**2+a[1]**2+a[2]**2}",
                    f"|a| = √({a[0]}²+{a[1]}²+{a[2]}²) = √{a[0]**2+a[1]**2+a[2]**2}。",
                    ['向量', '向量的模'], source, 1, kp_ids[0]))
    elif chapter_key == 'multivar':
        for _ in range(5):
            a = rng.randint(1, 4)
            b = rng.randint(1, 5)
            y0 = rng.randint(1, 3)
            val = 2 * a * y0
            add(mk_fill(f"设 z = {a}x²y + {b}y²，则 ∂z/∂x 在点 (1, {y0}) 处的值为 ______。", str(val),
                        f"∂z/∂x = {2*a}xy，代入 x=1、y={y0} 得 {val}。",
                        ['偏导数'], source, 2, kp_ids[0]))
        a = rng.randint(1, 5)
        b = rng.randint(1, 5)
        add(mk_fill(f"设 z = {a}x + {b}y，则全微分 dz = ______（写成 □dx+□dy 的形式）。", f"{a}dx+{b}dy",
                    f"∂z/∂x = {a}，∂z/∂y = {b}，故 dz = {a}dx + {b}dy。",
                    ['全微分'], source, 2, kp_ids[0]))
    elif chapter_key == 'double':
        for _ in range(2):
            a = rng.randint(2, 5)
            b = rng.randint(2, 4)
            add(mk_fill(f"设 D 为矩形区域 0≤x≤{a}，0≤y≤{b}，则 ∫∫_D 1 dσ = ______。", str(a * b),
                        f"被积函数为 1 的二重积分等于区域面积，S = {a}×{b} = {a*b}。",
                        ['二重积分', '几何意义'], source, 1, kp_ids[0]))
        for _ in range(2):
            m = rng.choice([2, 4])
            add(mk_fill(f"计算二次积分 ∫₀^{m} dx ∫₀^x dy = ______。", str(m * m // 2) if m % 2 == 0 else f"{m*m}/2",
                        f"原式 = ∫₀^{m} x dx = [x²/2]₀^{m} = {m}²/2。",
                        ['二重积分计算'], source, 2, kp_ids[0]))
    elif chapter_key == 'series':
        for k in [2, 3, 4]:
            ans = f"1/{k-1}" if k > 2 else "1"
            add(mk_fill(f"级数 ∑_(n=1)^∞ (1/{k})^n 的和为 ______。", ans,
                        f"这是首项 a₁=1/{k}、公比 q=1/{k} 的等比级数，|q|<1 收敛，和为 (1/{k})/(1-1/{k}) = {ans}。",
                        ['无穷级数', '几何级数'], source, 2, kp_ids[0]))
        add(mk_judge("级数 ∑_(n=1)^∞ 1/n² 是收敛的。", True,
                     "这是 p 级数，p=2>1，由 p 级数判别法知该级数收敛。", ['无穷级数', 'p级数'], source, kp_ids[0]))
        add(mk_fill("幂级数 ∑_(n=0)^∞ x^n 的收敛区间是 ______（写成 (a,b) 的形式）。", "(-1,1)",
                    "该级数为公比 x 的几何级数，|x|<1 时收敛，端点 x=±1 时发散，故收敛区间为 (-1,1)。",
                    ['幂级数', '收敛区间'], source, 2, kp_ids[0]))
        add(mk_fill("幂级数 ∑_(n=0)^∞ x^n/n! 的和函数为 ______。", "e^x",
                    "由 e^x 的麦克劳林展开式 e^x = ∑ x^n/n!，可知和函数为 e^x。",
                    ['幂级数', '和函数'], source, 3, kp_ids[0]))
    elif chapter_key == 'ode':
        for _ in range(2):
            p = rng.randint(1, 3)
            q = p + rng.randint(1, 3)
            opts = [f"{p} 和 {q}", f"{-p} 和 {-q}", f"{q} 和 {q+1}", f"{p} 和 {-q}"]
            rng.shuffle(opts)
            add(mk_choice(f"微分方程 y″ - {p+q}y′ + {p*q}y = 0 的特征根为（ ）。", opts, opts.index(f"{p} 和 {q}"),
                          f"特征方程 r² - {p+q}r + {p*q} = 0，即 (r-{p})(r-{q}) = 0，特征根为 r₁={p}，r₂={q}。",
                          ['微分方程', '特征方程'], source, 2, kp_ids[0]))
        for _ in range(2):
            k = rng.choice([2, 4, 6])
            c = rng.randint(1, 5)
            ans = k // 2 + c
            add(mk_fill(f"求微分方程 y′ = {k}x 满足 y(0) = {c} 的特解，则 y(1) = ______。", str(ans),
                        f"积分得 y = {k//2}x² + C，代入 y(0)={c} 得 C={c}，故 y(1) = {k//2}+{c} = {ans}。",
                        ['微分方程', '初值问题'], source, 2, kp_ids[0]))
        k = rng.randint(2, 4)
        opts = [f"Ce^({k}x)", f"Ce^(-{k}x)", f"Cx^{k}", f"C+{k}x"]
        rng.shuffle(opts)
        add(mk_choice(f"微分方程 y′ = {k}y 的通解是（ ）。", opts, opts.index(f"Ce^({k}x)"),
                      f"分离变量 dy/y = {k}dx，积分得 ln|y| = {k}x + C₁，即 y = Ce^({k}x)。",
                      ['微分方程', '通解'], source, 1, kp_ids[0]))
    elif chapter_key == 'linear':
        for _ in range(5):
            a, b, c, d = rng.randint(1, 5), rng.randint(1, 5), rng.randint(1, 5), rng.randint(1, 5)
            if a * d == b * c:
                d += 1
            add(mk_fill(f"二阶行列式 |{a} {b}; {c} {d}| 的值为 ______。", str(a * d - b * c),
                        f"二阶行列式 |a b; c d| = ad - bc = {a}×{d} - {b}×{c} = {a*d - b*c}。",
                        ['行列式'], source, 1, kp_ids[0]))
        for _ in range(2):
            k = rng.randint(2, 3)
            m = rng.randint(1, 4)
            ans = k ** 3 * m
            add(mk_fill(f"设 A 为 3 阶矩阵，且 |A| = {m}，则 |{k}A| = ______。", str(ans),
                        f"n 阶矩阵满足 |kA| = kⁿ|A|，故 |{k}A| = {k}³×{m} = {ans}。",
                        ['行列式性质', '矩阵'], source, 2, kp_ids[0]))
    return qs, n


def build_math_subject(sid, name, code, desc, color, chapters_spec, extra_curated=None):
    """chapters_spec: [(ch_name, ch_desc, [(kp_name, kp_desc, chapter_key), ...])]"""
    source = f"2026 河北专升本《{name}》考试说明题型"
    rng = random.Random(20260202 + sid)
    chapters_out = []
    n = 0
    for ci, (ch_name, ch_desc, kps) in enumerate(chapters_spec, start=1):
        ch_id = sid * 100 + ci
        kps_out = []
        kp_ids = []
        for ki, (kp_name, kp_desc, _key) in enumerate(kps, start=1):
            kp_id = sid * 1000 + ci * 100 + ki
            kps_out.append({"id": kp_id, "name": kp_name, "description": kp_desc})
            kp_ids.append(kp_id)
        key = kps[0][2]
        qs, n = gen_math_questions(name, key, kp_ids, rng, n, sid, source)
        chapters_out.append({"id": ch_id, "name": ch_name, "description": ch_desc,
                             "knowledgePoints": kps_out, "questions": qs})
    return {"id": sid, "name": name, "code": code, "description": desc, "color": color, "chapters": chapters_out}


MATH2_SPEC = [
    ("函数、极限与连续", "函数的概念与性质、两个重要极限、等价无穷小、连续与间断点。",
     [("函数与极限计算", "定义域、复合函数、两个重要极限、极限运算法则。", "limit"),
      ("连续与间断点", "连续性的判定、间断点分类。", "limit")]),
    ("一元函数微分学", "导数与微分、求导法则、中值定理与导数应用。",
     [("导数与微分", "导数定义与几何意义、基本求导公式、复合函数求导。", "deriv"),
      ("中值定理与导数应用", "极值、单调性、最值问题。", "deriv")]),
    ("一元函数积分学", "不定积分、定积分及其应用。",
     [("不定积分与定积分", "基本积分公式、牛顿-莱布尼茨公式。", "integral"),
      ("定积分的应用", "平面图形面积、旋转体体积。", "integral")]),
    ("多元函数微分学", "偏导数、全微分与多元函数极值。",
     [("偏导数与全微分", "一阶偏导数、全微分的计算。", "multivar")]),
    ("无穷级数", "数项级数的收敛性、几何级数与幂级数。",
     [("数项级数与幂级数", "几何级数、p 级数、收敛区间与和函数。", "series")]),
    ("常微分方程", "一阶微分方程与二阶常系数线性微分方程。",
     [("一阶与二阶常系数线性微分方程", "可分离变量方程、特征根法。", "ode")]),
    ("线性代数", "行列式、矩阵运算与逆矩阵。",
     [("行列式与矩阵", "二阶行列式、矩阵行列式性质。", "linear")]),
]

MATH1_EXTRA_SPEC = {
    301: ("limit", [3101, 3102]),
    302: ("deriv", [3201, 3202]),
    303: ("integral", [3301, 3302]),
    304: ("vector", [3401]),
    305: ("multivar", [3501]),
    306: ("double", [3601]),
    307: ("series", [3701]),
    308: ("ode", [3801]),
    309: ("linear", [3901]),
}


# ------------------------------------------------------------------ 英语词汇题

def gen_english_extra(en_subject, rng):
    source = "2026 河北专升本《英语》核心词汇"
    qs = []
    # 词汇挂到"语法与词汇"章的 kp 2203（高频词汇与短语辨析）
    words = VOCAB
    n_pool = len(words)
    used = set()
    used_meaning = set()
    single_n = 0
    fill_n = 0
    idxs = list(range(n_pool))
    rng.shuffle(idxs)
    for k, i in enumerate(idxs):
        w, meaning = words[i]
        # 单选题：选词义
        if single_n < 100:
            distract = []
            tries = 0
            while len(distract) < 3 and tries < 200:
                j = rng.randrange(n_pool)
                tries += 1
                wj, mj = words[j]
                if j != i and mj not in distract and mj != meaning:
                    distract.append(mj)
            opts = [meaning] + distract
            rng.shuffle(opts)
            stem = f"单词 “{w}” 的中文意思是（ ）。"
            q = mk_choice(stem, opts, opts.index(meaning),
                          f"{w} 意为“{meaning}”；其余选项分别是其他单词的词义。",
                          ["词汇", "词义辨析"], source, 2, 2203)
            qs.append(q)
            single_n += 1
        # 填空题：看中文写单词（同一中文释义只出一道，避免一义多词造成歧义）
        if fill_n < 100 and meaning not in used_meaning:
            used_meaning.add(meaning)
            q = mk_fill(f"根据中文释义写出对应的英文单词：{meaning} → ______（只需写单词本身）。", w,
                        f"“{meaning}”对应的英文单词是 {w}。",
                        ["词汇", "单词拼写"], source, 2, 2203)
            qs.append(q)
            fill_n += 1
    # 追加到"语法与词汇"章（202）：按科目现有最大题号顺延编号
    max_no = 0
    for ch in en_subject['chapters']:
        for q in ch['questions']:
            max_no = max(max_no, q['id'] - 20000)
    for ch in en_subject['chapters']:
        if ch['id'] == 202:
            for qq in qs:
                max_no += 1
                qq['id'] = 20000 + max_no
            ch['questions'].extend(qs)
            break
    return len(qs)


# ------------------------------------------------------------------ 信息技术概论数值题

def gen_it_extra(it_subject, rng):
    source = "2026 河北专升本《信息技术概论》考试说明题型"
    qs = []

    def add(q):
        qs.append(q)

    # 数制转换 → 二进制
    for _ in range(16):
        n = rng.randint(20, 250)
        ans = bin(n)[2:]
        cand = [ans, bin(n + 1)[2:], bin(n + 2)[2:], bin(n ^ 1)[2:]]
        cand = list(dict.fromkeys(cand))
        while len(cand) < 4:
            cand.append(bin(n + rng.randint(3, 9))[2:])
        cand = cand[:4]
        rng.shuffle(cand)
        add(mk_choice(f"十进制数 {n} 转换为二进制数是（ ）。", cand, cand.index(ans),
                      f"用除 2 取余法：{n} = {ans}₂。", ["数制转换", "二进制"], source, 2, 9101))
    # 十进制 → 十六进制
    for _ in range(10):
        n = rng.randint(30, 255)
        ans = format(n, 'X')
        cand = [ans, format(n + 1, 'X'), format(n - 1, 'X'), format(n + 2, 'X')]
        cand = list(dict.fromkeys(cand))
        while len(cand) < 4:
            cand.append(format(n + rng.randint(3, 9), 'X'))
        cand = cand[:4]
        rng.shuffle(cand)
        add(mk_choice(f"十进制数 {n} 转换为十六进制数是（ ）。", cand, cand.index(ans),
                      f"{n} = {format(n, 'X')}₁₆（十六进制逢十六进一）。", ["数制转换", "十六进制"], source, 2, 9101))
    # 二进制 → 十进制
    for _ in range(10):
        n = rng.randint(20, 200)
        b = bin(n)[2:]
        cand = [str(n), str(n + 1), str(n - 1), str(n + 2)]
        cand = list(dict.fromkeys(cand))
        rng.shuffle(cand)
        add(mk_choice(f"二进制数 {b} 转换为十进制数是（ ）。", cand, cand.index(str(n)),
                      f"{b}₂ = {n}₁₀（按权展开求和）。", ["数制转换", "二进制转十进制"], source, 2, 9101))
    # 存储单位换算填空
    for _ in range(10):
        g = rng.randint(1, 4)
        add(mk_fill(f"{g}GB 等于 ______ MB。", str(g * 1024),
                    f"1GB = 1024MB，故 {g}GB = {g}×1024 = {g*1024}MB。", ["存储单位"], source, 1, 9101))
    add(mk_fill("英文字母大写 A 的 ASCII 码值为 65，则小写字母 a 的 ASCII 码值为 ______。", "97",
                "ASCII 码中大写字母与小写字母相差 32，65+32=97。", ["ASCII码"], source, 2, 9101))
    add(mk_fill("1 个字节（Byte）等于 ______ 位（bit）。", "8",
                "1 Byte = 8 bit，是计算机中最基本的存储单位换算关系。", ["存储单位"], source, 1, 9101))
    max_no = 0
    for ch in it_subject['chapters']:
        for q in ch['questions']:
            max_no = max(max_no, q['id'] - 90000)
    for ch in it_subject['chapters']:
        if ch['id'] == 901:
            for qq in qs:
                max_no += 1
                qq['id'] = 90000 + max_no
            ch['questions'].extend(qs)
            break
    return len(qs)


# ------------------------------------------------------------------ 套卷合成

def build_papers(subjects, rng):
    papers = []
    pid = 1001
    cn = ['一', '二', '三']
    for s in subjects:
        sid = s['id']
        allq = []
        for ch in s['chapters']:
            allq.extend(ch['questions'])
        if not allq:
            continue
        total_score = 100 if sid in (1, 2) else 150
        dur = 60 if sid in (1, 2) else 90
        for k in range(3):
            count = 15 if len(allq) >= 60 else (12 if len(allq) >= 40 else min(10, len(allq)))
            if sid in (3, 4):
                quota_types = [(1, 0.5), (4, 0.5)]
            elif sid == 2:
                quota_types = [(1, 0.7), (4, 0.3)]
            else:
                quota_types = [(1, 0.55), (2, 0.2), (4, 0.25)]
            pools = {}
            for q in allq:
                pools.setdefault(q['type'], []).append(q)
            for arr in pools.values():
                arr2 = arr[:]
                rng.shuffle(arr2)
                arr[:] = arr2
            chosen = []
            target = {}
            for t, ratio in quota_types:
                target[t] = int(round(count * ratio))
            # 修正总数
            diff = count - sum(target.values())
            target[quota_types[0][0]] += diff
            for t, _ in quota_types:
                take = min(target[t], len(pools.get(t, [])))
                chosen.extend(pools.get(t, [])[:take])
                if t in pools:
                    pools[t] = pools[t][take:]
            if len(chosen) < count:
                rest = []
                for t, arr in pools.items():
                    rest.extend(arr)
                rng.shuffle(rest)
                chosen.extend(rest[:count - len(chosen)])
            chosen = chosen[:count]
            # 分值分配（精确到 0.1，合计等于 total_score）
            total_cents = int(round(total_score * 10))
            base = total_cents // count
            rem = total_cents - base * count
            scores = [base] * count
            for i in range(rem):
                scores[i] += 1
            scores = [round(x / 10.0, 1) for x in scores]
            ptype = 'mock' if k < 2 else 'sprint'
            title = f"{s['name']} · {'全真模拟卷' if k < 2 else '冲刺卷'}（{cn[k]}）"
            papers.append({
                "id": pid, "title": title, "subjectId": sid, "paperType": ptype, "durationMin": dur,
                "totalScore": total_score, "questionCount": count,
                "description": f"按 2026 河北专升本《{s['name']}》题型结构组卷：{count} 题，满分 {total_score} 分，限时 {dur} 分钟；提交后即时出分并显示逐题解析。",
                "sortNo": k + 1,
                "questions": [{"orderNo": i + 1, "questionId": q['id'], "score": scores[i]} for i, q in enumerate(chosen)],
            })
            pid += 1
    return papers


# ------------------------------------------------------------------ 组装 & 输出

def main():
    # 1) 既有精编题
    zz = load_json('01-zz.json')
    en = load_json('02-en.json')
    m1 = load_json('03-math1.json')
    it = load_json('04-it.json')
    # IT：subject 4→9，chapter 401..406→901..906，kp 4xyz→9xyz，题目 4xxxx→9xxxx
    it['id'] = 9
    for ch in it['chapters']:
        old_ch = ch['id']
        ch['id'] = 900 + (old_ch - 400)
        for kp in ch['knowledgePoints']:
            old_kp = kp['id']
            kp['id'] = 9000 + (old_kp % 1000)
        for q in ch['questions']:
            q['id'] = 90000 + (q['id'] - 40000)
            q['kpId'] = 9000 + (q['kpId'] % 1000)

    subjects = {1: zz, 2: en, 3: m1, 9: it}

    # 2) 语句型专业科目
    for meta in CONTENT_A + CONTENT_B:
        subjects[meta['id']] = gen_statement_subject(meta)

    # 3) 高数（二） + 高数（一）模板加题
    subjects[4] = build_math_subject(4, '高等数学（二）', 'MATH2',
                                     '2026 河北专升本经济学类、管理学类、农学类专业考核科目 2，满分 150 分，考试时长 90 分钟；考函数极限连续、一元微积分、多元函数微分学、无穷级数、常微分方程与线性代数（不含向量代数与空间解析几何、二重积分）。',
                                     '#0284c7', MATH2_SPEC)
    rng_m1 = random.Random(20260303)
    src1 = "2026 河北专升本《高等数学（一）》考试说明题型"
    last_no = 0
    for ch in subjects[3]['chapters']:
        for q in ch['questions']:
            last_no = max(last_no, q['id'] - 30000)
    for ch in subjects[3]['chapters']:
        spec = MATH1_EXTRA_SPEC.get(ch['id'])
        if not spec:
            continue
        key, kp_ids = spec
        qs, last_no = gen_math_questions('高等数学（一）', key, kp_ids, rng_m1, last_no, 3, src1)
        ch['questions'].extend(qs)

    # 4) 英语词汇加题
    rng_en = random.Random(20260404)
    gen_english_extra(subjects[2], rng_en)

    # 5) 信息技术概论模板加题
    rng_it = random.Random(20260505)
    gen_it_extra(subjects[9], rng_it)

    # 6) 科目排序并清理内部字段
    ordered = [subjects[k] for k in sorted(subjects.keys())]
    for si, s in enumerate(ordered, start=1):
        s['_sort'] = si
        for ch in s['chapters']:
            for q in ch['questions']:
                q.pop('_texts', None)

    # 6.5) 质量守门：科目内题干去重；来源统一标注为「仿真练习」（不冒充真题）
    for s in ordered:
        seen_stems = set()
        for ch in s['chapters']:
            kept = []
            for q in ch['questions']:
                if q['stem'] in seen_stems:
                    continue
                seen_stems.add(q['stem'])
                kept.append(q)
            ch['questions'] = kept
        for ch in s['chapters']:
            for q in ch['questions']:
                src = q.get('source') or ''
                src = src.replace('考试说明题型', '考试说明·仿真练习')
                if src == '2026 河北专升本《英语》核心词汇':
                    src = '2026 河北专升本《英语》考纲词汇·仿真练习'
                elif src == '2026 河北专升本《英语》考试说明题型':
                    src = '2026 河北专升本《英语》考试说明·仿真练习'
                q['source'] = src

    # 7) 专业对照表
    majors = []
    for i, (cat, name, mlist, s1, n1, s2, n2) in enumerate(MAJORS, start=1):
        majors.append({"id": i, "category": cat, "name": name, "majors": mlist,
                       "exam1SubjectId": s1, "exam1Name": n1, "exam2SubjectId": s2, "exam2Name": n2, "sortNo": i})

    # 8) 套卷
    rng_p = random.Random(20260606)
    papers = build_papers(ordered, rng_p)

    # 9) 写出 seed-data.json
    seed = {"subjects": ordered, "majors": majors, "papers": papers}
    with io.open(os.path.join(SEED_DIR, 'seed-data.json'), 'w', encoding='utf-8', newline='\n') as f:
        f.write(json.dumps(seed, ensure_ascii=False, indent=2) + '\n')

    # 统计
    nch = sum(len(s['chapters']) for s in ordered)
    nkp = sum(len(ch['knowledgePoints']) for s in ordered for ch in s['chapters'])
    nq = sum(len(ch['questions']) for s in ordered for ch in s['chapters'])
    print('subjects', len(ordered), 'chapters', nch, 'kps', nkp, 'questions', nq, 'majors', len(majors), 'papers', len(papers))
    for s in ordered:
        print(' ', s['id'], s['name'], 'ch', len(s['chapters']), 'kp', sum(len(c['knowledgePoints']) for c in s['chapters']),
              'q', sum(len(c['questions']) for c in s['chapters']))

    # 10) 写出 SQL 数据段
    write_sql(ordered, majors, papers)


def q(s):
    return "'" + str(s).replace("'", "''") + "'"


def opt_json(qq):
    opts = qq.get('options') or []
    arr = []
    for i, o in enumerate(opts):
        key = chr(65 + i)
        text = o
        if len(o) > 2 and o[1] == '.' and o[0].isalpha():
            text = o[2:].strip()
        arr.append({"key": key, "text": text})
    return json.dumps(arr, ensure_ascii=False)


ANNOUNCEMENTS_SQL = """
-- ==================== 通知公告 ====================
INSERT INTO prep_exam.announcement (id, title, content, type, target_role, creator_id, creator_name, top_flag, status, create_time, update_time) VALUES (1, '欢迎使用河北专升本智能备考系统', TO_CLOB('本系统按 2026 年河北专升本最新考试设置构建：公共文化课为政治、英语（各 100 分、60 分钟），专业考核科目 1、科目 2（各 150 分、90 分钟），总分 500 分，覆盖经济学类、管理学类、理工类、农学类、教育学类、文学类、法学类、历史学类、医学类、艺术类共 10 大类全部专业考生。学生端可智能刷题、套卷模考、错题复盘与学情分析；教师端维护题库并跟踪学情；管理员端管理账号与角色。'), 'system', 'all', NULL, '系统管理员', 1, 1, SYSTIMESTAMP, SYSTIMESTAMP);
INSERT INTO prep_exam.announcement (id, title, content, type, target_role, creator_id, creator_name, top_flag, status, create_time, update_time) VALUES (2, '河北专升本阶段模考安排', TO_CLOB('河北专升本总分 500 分：政治 100 分、英语 100 分、专业考核科目 1 与科目 2 各 150 分。建议每周在“模拟考试 → 套卷模考”中完成 2~4 套限时套卷（政治、英语各 60 分钟，专业科目各 90 分钟），交卷后查看逐题解析并把错题加入错题本与学习计划。'), 'exam', 'student', NULL, '教学老师', 0, 1, SYSTIMESTAMP, SYSTIMESTAMP);
INSERT INTO prep_exam.announcement (id, title, content, type, target_role, creator_id, creator_name, top_flag, status, create_time, update_time) VALUES (3, '题库与套卷更新说明（河北专升本全专业版）', TO_CLOB('题库按 2026 年河北专升本考试说明重写并扩容：政治、英语、高等数学（一）、高等数学（二）及经济学基础、管理学原理、化工原理、工程力学、信息技术概论、教育心理学、动物生物化学、鱼类学、植物学、园林花卉学、外语专业综合、新媒体概论、法理学、中国近现代史纲要、解剖生理学、生理学、文史基础、人体解剖学、艺术概论等 23 个科目，配套专业对照表（10 大类 42 个专业门类）与全真模拟套卷。教师可在题库管理中按章节、知识点筛选与维护。'), 'course', 'teacher', NULL, '教学老师', 0, 1, SYSTIMESTAMP, SYSTIMESTAMP);

"""


def write_sql(subjects, majors, papers):
    out = []
    for s in subjects:
        out.append(f"-- ==================== 科目：{s['name']} ====================")
        out.append("INSERT INTO prep_exam.subject (id, name, code, description, color, sort_no, create_time) VALUES "
                   f"({s['id']}, {q(s['name'])}, {q(s['code'])}, {q(s['description'])}, {q(s['color'])}, {s['_sort']}, SYSTIMESTAMP);")
        for ch_i, ch in enumerate(s['chapters'], start=1):
            out.append("INSERT INTO prep_exam.chapter (id, subject_id, name, description, sort_no, create_time) VALUES "
                       f"({ch['id']}, {s['id']}, {q(ch['name'])}, {q(ch.get('description') or '')}, {ch_i}, SYSTIMESTAMP);")
            for kp_i, kp in enumerate(ch['knowledgePoints'], start=1):
                out.append("INSERT INTO prep_exam.knowledge_point (id, subject_id, chapter_id, name, description, sort_no, create_time) VALUES "
                           f"({kp['id']}, {s['id']}, {ch['id']}, {q(kp['name'])}, {q(kp.get('description') or '')}, {kp_i}, SYSTIMESTAMP);")
            for qq in ch['questions']:
                t = qq['type']
                oj = 'NULL' if t in (3, 4) else 'TO_CLOB(' + q(opt_json(qq)) + ')'
                tags = ','.join(qq.get('tags') or [])
                out.append("INSERT INTO prep_exam.question (id, subject_id, chapter_id, kp_id, question_type, difficulty, stem, options_json, answer, analysis, tags, source, status, creator_id, create_time, update_time) VALUES "
                           f"({qq['id']}, {s['id']}, {ch['id']}, {qq['kpId']}, {t}, {qq.get('difficulty', 3)}, {q(qq['stem'])}, {oj}, {q(qq['answer'])}, TO_CLOB({q(qq['analysis'])}), {q(tags)}, {q(qq.get('source') or '')}, 1, 1, SYSTIMESTAMP, SYSTIMESTAMP);")
        out.append('')
    out.append(ANNOUNCEMENTS_SQL.strip('\n'))
    out.append('')
    # 专业对照
    out.append('-- ==================== 2026 河北专升本专业对照表 ====================')
    for m in majors:
        e1 = 'NULL' if m['exam1SubjectId'] is None else str(m['exam1SubjectId'])
        e2 = 'NULL' if m['exam2SubjectId'] is None else str(m['exam2SubjectId'])
        out.append("INSERT INTO prep_exam.exam_major (id, category, name, majors, exam1_subject_id, exam1_name, exam2_subject_id, exam2_name, sort_no, create_time) VALUES "
                   f"({m['id']}, {q(m['category'])}, {q(m['name'])}, {q(m['majors'])}, {e1}, {q(m['exam1Name'])}, {e2}, {q(m['exam2Name'])}, {m['sortNo']}, SYSTIMESTAMP);")
    out.append('')
    # 套卷
    out.append('-- ==================== 全真模拟套卷 ====================')
    for p in papers:
        out.append("INSERT INTO prep_exam.exam_paper (id, title, subject_id, paper_type, duration_min, total_score, question_count, description, sort_no, status, create_time) VALUES "
                   f"({p['id']}, {q(p['title'])}, {p['subjectId']}, {q(p['paperType'])}, {p['durationMin']}, {p['totalScore']}, {p['questionCount']}, {q(p['description'])}, {p['sortNo']}, 1, SYSTIMESTAMP);")
        for item in p['questions']:
            out.append("INSERT INTO prep_exam.exam_paper_question (id, paper_id, question_id, order_no, score) VALUES "
                       f"({p['id'] * 1000 + item['orderNo']}, {p['id']}, {item['questionId']}, {item['orderNo']}, {item['score']});")
        out.append('')
    out.append('COMMIT;')
    data_sql = '\n'.join(out) + '\n'

    # 写 01（全新库）：保留建表前缀 + 新数据
    p01 = os.path.join(ROOT, 'db', '01-prep-exam-system-oracle-init.sql')
    s01 = io.open(p01, encoding='utf-8').read()
    marker = '-- ==================== 科目：'
    idx = s01.index(marker)
    s01 = s01[:idx] + data_sql
    s01 = s01.replace('-- 数据：3 账号 / 4 科目（政治、英语、高等数学（一）、信息技术概论）/ 25 章节 / 46 知识点 / 180 道题 / 3 公告（河北专升本 2026 版）',
                      '-- 数据：3 账号 / 23 科目 / 100+ 章节 / 180+ 知识点 / 1800+ 道题 / 12 张业务表数据 / 42 个专业门类对照 / 60+ 套全真模拟套卷（河北专升本 2026 全专业版）')
    io.open(p01, 'w', encoding='utf-8', newline='\n').write(s01)

    # 写 02（旧库升级）：PL/SQL 补表补列 + 清旧数据 + 重灌
    head = """-- ============================================================================
-- 河北专升本智能备考系统 · Oracle 11g 旧库升级脚本（补表 + 题库升级 / 扩容）
-- 用途：1) 幂等补建 announcement / announcement_read / operation_log / exam_paper /
--          exam_paper_question / exam_major 表，并给 exam_record 增加 paper_id 列；
--       2) 清空旧题库与依赖旧题号的学习数据、套卷、专业对照，写入 2026 河北专升本全专业版
--          题库（23 科目 / 1800+ 题）、全真模拟套卷（60+ 套）与专业对照表（10 大类 42 个专业门类）。
--       保留 sys_user（账号）与 operation_log（操作审计日志）。
-- 执行：DataGrip 或 sqlplus 连接 SYSTEM/SYS 或 prep_exam 后，整文件执行；可重复执行。
-- 全新库请执行 01-prep-exam-system-oracle-init.sql
-- ============================================================================

DECLARE
    v_cnt NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_cnt FROM all_tables WHERE owner = 'PREP_EXAM' AND table_name = 'ANNOUNCEMENT';
    IF v_cnt = 0 THEN
        EXECUTE IMMEDIATE 'CREATE TABLE prep_exam.announcement (
            id           NUMBER(19)         NOT NULL,
            title        VARCHAR2(200 CHAR) NOT NULL,
            content      CLOB               NOT NULL,
            type         VARCHAR2(20 CHAR)  DEFAULT ''notice'' NOT NULL,
            target_role  VARCHAR2(20 CHAR)  DEFAULT ''all'' NOT NULL,
            creator_id   NUMBER(19),
            creator_name VARCHAR2(50 CHAR),
            top_flag     NUMBER(1)          DEFAULT 0 NOT NULL,
            status       NUMBER(1)          DEFAULT 1 NOT NULL,
            create_time  TIMESTAMP          DEFAULT SYSTIMESTAMP NOT NULL,
            update_time  TIMESTAMP          DEFAULT SYSTIMESTAMP NOT NULL,
            CONSTRAINT pk_announcement PRIMARY KEY (id)
        )';
        EXECUTE IMMEDIATE 'COMMENT ON TABLE prep_exam.announcement IS ''通知公告表''';
        EXECUTE IMMEDIATE 'CREATE INDEX prep_exam.idx_announcement_role ON prep_exam.announcement (status, target_role, create_time)';
    END IF;

    SELECT COUNT(*) INTO v_cnt FROM all_tables WHERE owner = 'PREP_EXAM' AND table_name = 'ANNOUNCEMENT_READ';
    IF v_cnt = 0 THEN
        EXECUTE IMMEDIATE 'CREATE TABLE prep_exam.announcement_read (
            id              NUMBER(19) NOT NULL,
            announcement_id NUMBER(19) NOT NULL,
            user_id         NUMBER(19) NOT NULL,
            read_time       TIMESTAMP  DEFAULT SYSTIMESTAMP NOT NULL,
            CONSTRAINT pk_announcement_read PRIMARY KEY (id),
            CONSTRAINT uk_announcement_read UNIQUE (announcement_id, user_id)
        )';
        EXECUTE IMMEDIATE 'CREATE INDEX prep_exam.idx_announcement_read_user ON prep_exam.announcement_read (user_id)';
    END IF;

    SELECT COUNT(*) INTO v_cnt FROM all_tables WHERE owner = 'PREP_EXAM' AND table_name = 'OPERATION_LOG';
    IF v_cnt = 0 THEN
        EXECUTE IMMEDIATE 'CREATE TABLE prep_exam.operation_log (
            id          NUMBER(19)         NOT NULL,
            user_id     NUMBER(19),
            username    VARCHAR2(50 CHAR),
            role        VARCHAR2(20 CHAR),
            module      VARCHAR2(50 CHAR)  NOT NULL,
            action      VARCHAR2(50 CHAR)  NOT NULL,
            target      VARCHAR2(200 CHAR),
            detail      CLOB,
            ip          VARCHAR2(64 CHAR),
            create_time TIMESTAMP          DEFAULT SYSTIMESTAMP NOT NULL,
            CONSTRAINT pk_operation_log PRIMARY KEY (id)
        )';
        EXECUTE IMMEDIATE 'COMMENT ON TABLE prep_exam.operation_log IS ''操作审计日志表''';
        EXECUTE IMMEDIATE 'CREATE INDEX prep_exam.idx_operation_log_time ON prep_exam.operation_log (create_time)';
        EXECUTE IMMEDIATE 'CREATE INDEX prep_exam.idx_operation_log_module ON prep_exam.operation_log (module, create_time)';
    END IF;

    SELECT COUNT(*) INTO v_cnt FROM all_tables WHERE owner = 'PREP_EXAM' AND table_name = 'EXAM_PAPER';
    IF v_cnt = 0 THEN
        EXECUTE IMMEDIATE 'CREATE TABLE prep_exam.exam_paper (
            id             NUMBER(19) NOT NULL,
            title          VARCHAR2(200 CHAR) NOT NULL,
            subject_id     NUMBER(19) NOT NULL,
            paper_type     VARCHAR2(20 CHAR) DEFAULT ''mock'' NOT NULL,
            duration_min   NUMBER(4) DEFAULT 60 NOT NULL,
            total_score    NUMBER(6,1) DEFAULT 100 NOT NULL,
            question_count NUMBER(4) DEFAULT 0 NOT NULL,
            description    VARCHAR2(500 CHAR),
            sort_no        NUMBER(4) DEFAULT 0 NOT NULL,
            status         NUMBER(1) DEFAULT 1 NOT NULL,
            create_time    TIMESTAMP DEFAULT SYSTIMESTAMP NOT NULL,
            CONSTRAINT pk_exam_paper PRIMARY KEY (id)
        )';
        EXECUTE IMMEDIATE 'CREATE INDEX prep_exam.idx_exam_paper_subject ON prep_exam.exam_paper (subject_id, sort_no)';
    END IF;

    SELECT COUNT(*) INTO v_cnt FROM all_tables WHERE owner = 'PREP_EXAM' AND table_name = 'EXAM_PAPER_QUESTION';
    IF v_cnt = 0 THEN
        EXECUTE IMMEDIATE 'CREATE TABLE prep_exam.exam_paper_question (
            id          NUMBER(19) NOT NULL,
            paper_id    NUMBER(19) NOT NULL,
            question_id NUMBER(19) NOT NULL,
            order_no    NUMBER(4) NOT NULL,
            score       NUMBER(5,1) NOT NULL,
            CONSTRAINT pk_exam_paper_question PRIMARY KEY (id)
        )';
        EXECUTE IMMEDIATE 'CREATE INDEX prep_exam.idx_exam_paper_q_paper ON prep_exam.exam_paper_question (paper_id, order_no)';
    END IF;

    SELECT COUNT(*) INTO v_cnt FROM all_tables WHERE owner = 'PREP_EXAM' AND table_name = 'EXAM_MAJOR';
    IF v_cnt = 0 THEN
        EXECUTE IMMEDIATE 'CREATE TABLE prep_exam.exam_major (
            id               NUMBER(19) NOT NULL,
            category         VARCHAR2(50 CHAR) NOT NULL,
            name             VARCHAR2(100 CHAR) NOT NULL,
            majors           VARCHAR2(2000 CHAR),
            exam1_subject_id NUMBER(19),
            exam1_name       VARCHAR2(100 CHAR) NOT NULL,
            exam2_subject_id NUMBER(19),
            exam2_name       VARCHAR2(100 CHAR) NOT NULL,
            sort_no          NUMBER(4) DEFAULT 0 NOT NULL,
            create_time      TIMESTAMP DEFAULT SYSTIMESTAMP NOT NULL,
            CONSTRAINT pk_exam_major PRIMARY KEY (id)
        )';
    END IF;

    SELECT COUNT(*) INTO v_cnt FROM user_tab_cols WHERE table_name = 'EXAM_RECORD' AND column_name = 'PAPER_ID';
    IF v_cnt = 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE prep_exam.exam_record ADD (paper_id NUMBER(19))';
    END IF;
END;
/

-- ============================================================================
-- 第二部分：题库升级 / 扩容（幂等，可重复执行）
-- 说明：清空旧题库、套卷、专业对照表及依赖旧题号的学习记录；账号与操作日志保留。
-- ============================================================================
DELETE FROM prep_exam.exam_paper_question WHERE 1=1;
DELETE FROM prep_exam.exam_paper WHERE 1=1;
DELETE FROM prep_exam.exam_major WHERE 1=1;
DELETE FROM prep_exam.exam_answer WHERE 1=1;
DELETE FROM prep_exam.exam_record WHERE 1=1;
DELETE FROM prep_exam.study_record WHERE 1=1;
DELETE FROM prep_exam.wrong_question WHERE 1=1;
DELETE FROM prep_exam.favorite WHERE 1=1;
DELETE FROM prep_exam.knowledge_mastery WHERE 1=1;
DELETE FROM prep_exam.study_plan WHERE 1=1;
DELETE FROM prep_exam.announcement_read WHERE 1=1;
DELETE FROM prep_exam.question WHERE 1=1;
DELETE FROM prep_exam.knowledge_point WHERE 1=1;
DELETE FROM prep_exam.chapter WHERE 1=1;
DELETE FROM prep_exam.subject WHERE 1=1;
DELETE FROM prep_exam.announcement WHERE 1=1;

"""
    p02 = os.path.join(ROOT, 'db', '02-prep-exam-system-oracle-upgrade.sql')
    io.open(p02, 'w', encoding='utf-8', newline='\n').write(head + data_sql)


if __name__ == '__main__':
    main()
