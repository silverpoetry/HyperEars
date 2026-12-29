import { readFileSync, writeFileSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const read = file => readFileSync(file, "utf8").replaceAll("\r\n", "\n");
const resources = "system-module/src/main/resources/hyperears";
const output = "docs/models.md";

function records(file) {
  const [header, ...lines] = read(file).trimEnd().split("\n");
  const names = header.split("\t");
  return lines.map((line, index) => {
    const values = line.split("\t");
    if (values.length !== names.length || values.includes("")) throw Error(file + " line " + (index + 2));
    return Object.fromEntries(names.map((key, i) => [key, values[i]]));
  });
}

const res = "system-module/src/main/res";
const languageTags = [...read(res + "/xml/locales_config.xml").matchAll(/<locale android:name="([^"]+)"/g)]
  .map(match => match[1]);

function translations(tag) {
  const folder = tag === "en" ? "values" :
    tag.includes("-") ? "values-b+" + tag.replaceAll("-", "+") : "values-" + tag;
  const entries = new Map();
  for (const file of ["strings", "card_strings"]) {
    const xml = read(res + "/" + folder + "/" + file + ".xml");
    for (const [, name, raw] of xml.matchAll(/<string name="(\w+)">([^<]+)<\/string>/g)) {
      if (entries.has(name)) throw Error(tag + ": duplicate translation for " + name);
      entries.set(name, raw.replace(/^"|"$/g, "").replaceAll("&amp;", "&").replaceAll("&lt;", "<")
        .replaceAll("&gt;", ">").replaceAll("\\'", "'").replaceAll("\\\"", "\""));
    }
  }
  return entries;
}

export function renderCatalog() {
  const locales = languageTags.map(translations);
  const primary = locales[languageTags.indexOf("zh-Hans")];
  const label = key => {
    if (locales.some(strings => !strings.get(key))) throw Error("Missing translation for " + key);
    return primary.get(key);
  };
  const display = text => text.startsWith("@") ? label(text.slice(1)) : text;
  const catalog = read("system-module/src/main/java/dev/hyperears/ui/about/CompatibilityCatalog.kt");
  const labels = new Map([...catalog.matchAll(/^    ([A-Z_]+)\(R\.string\.(\w+)\)/gm)].map(m => [m[1], m[2]]));
  // The compact type is shared by several paths. Keep the actual target visible in the table.
  const pathScope = new Map([
    ["SONY_MODES", "Sony 电量与模式"],
    ["SONY_BATTERY", "Sony 电量"],
    ["BMAP", "BMAP 产品 ID"],
    ["BMAP_DISCOVERY", "BMAP 能力查询"],
    ["AUTO_STANDARD", "标准蓝牙"],
    ["AUTO_BRAND", "优先使用品牌基础适配"],
    ["BRAND", "品牌基础适配"],
    ["STANDARD", "通用蓝牙"],
  ]);
  const paths = new Map();
  for (const [, key, kind, text] of catalog.matchAll(/^    ([A-Z_]+)\(MatchKind\.(\w+), R\.string\.(\w+)\)/gm)) {
    const name = [label(labels.get(kind)), pathScope.get(key)].filter(Boolean).join(" · ");
    paths.set(key, { name, note: label(text) });
  }
  const lines = [
    "# 耳机型号速查", "",
    "这里与 HyperEars「关于 → 兼容性」共用一份清单。搜索耳机名称或[型号编号](#型号编号和搜索词)，查看支持的电量显示和模式。", "",
    "点“实现”查看原始 PR 或项目提交。另见[识别与回退](#识别与回退)和[社区贡献与设备反馈](#社区贡献与设备反馈)。", "",
    "点“证据”查看协议来源，或查阅[分项复核记录](#分项复核记录)，了解实际测试过的功能。“原版实测”表示贡献者测试过原版，维护版改动仍待复核。详见[兼容性说明](compatibility.md)。", "",
    "<!-- Generated with node tools/compatibility.mjs -->", "",
  ];
  const modelNames = new Map();
  const missingEvidence = new Set();
  const missingSource = new Set();
  const names = new Set();
  const groups = new Map();
  const aliases = [];
  for (const row of records(resources + "/compatibility.tsv")) {
    const { id, brand, model, evidence, battery, controls, source, form } = row;
    if (!/^[a-z0-9-]+\.md$/.test(source)) throw Error("Unexpected protocol path: " + source);
    const title = display(brand);
    const name = display(model);
    const identity = (title + "/" + name).toLowerCase();
    if (modelNames.has(id) || names.has(identity)) throw Error("Duplicated catalog entry " + id);
    modelNames.set(id, name);
    if (evidence === "VERIFIED" || evidence === "ORIGINAL") missingEvidence.add(id);
    if (evidence === "PUBLIC_IMPLEMENTATION" || evidence === "REFERENCE_PROTOCOL") missingSource.add(id);
    names.add(identity);
    if (!["HEADPHONES", "TWS", "MIXED"].includes(form)) throw Error("Invalid form " + id);
    if (!groups.has(title)) groups.set(title, []);
    const proof = "[" + label(labels.get(evidence)) + "](" + source + ")";
    const route = paths.get(row.connection);
    if (!route) throw Error("Unknown connection path for " + id);
    groups.get(title).push({ id, cells: [name, label(labels.get(battery)), label(controls), proof, route.name] });
    const terms = row.aliases.split("|").filter(term =>
      term !== "-" && !name.toLowerCase().includes(term.toLowerCase()),
    );
    if (terms.length) aliases.push("| " + [title, name, terms.join("、")].join(" | ") + " |");
  }
  const contributorCode = read("system-module/src/main/java/dev/hyperears/ui/about/ContributorsScreen.kt");
  const roles = new Map([...contributorCode.matchAll(/^    ([A-Z_]+)\(R\.string\.(\w+)\)/gm)].map(m => [m[1], m[2]]));
  const accounts = new Map();
  const logins = new Map();
  const credits = new Set();
  const implementers = new Map();
  const community = [];
  for (const { login, githubId, work, source, role, models } of records(resources + "/contributors.tsv")) {
    if (!/^[A-Za-z0-9-]+$/.test(login) || !/^[1-9]\d*$/.test(githubId) || !roles.has(role)) {
      throw Error("Invalid contributor, numeric GitHub ID or role for " + login);
    }
    const key = login.toLowerCase();
    if ((accounts.get(key) ?? githubId) !== githubId || (logins.get(githubId) ?? key) !== key) {
      throw Error("Inconsistent GitHub identity for " + login);
    }
    accounts.set(key, githubId);
    logins.set(githubId, key);
    display(work);
    label(roles.get(role));
    const isCommit = /^commit\/[a-f0-9]{40}$/.test(source);
    const isThread = /^(pull|issues)\/[1-9]\d*(#issuecomment-[1-9]\d*)?$/.test(source);
    if ((role === "PROJECT" ? source !== "-" : !isCommit && !isThread) ||
        (role === "IMPLEMENTATION") !== isCommit || (role === "AUTHOR" && !/^pull\/\d+$/.test(source)) ||
        (models === "-") !== ["PROJECT", "COMMUNITY"].includes(role)) {
      throw Error("Check role, original source and model scope for " + login);
    }
    const isPrimary = role === "AUTHOR" || role === "IMPLEMENTATION";
    const url = "https://github.com/silverpoetry/HyperEars/" + source;
    if (!isPrimary && models !== "-") {
      const number = source.split("/")[1].split("#")[0];
      const ref = (source.startsWith("pull/") ? "PR #" : "Issue #") + number;
      community.push("| " + [display(work), login, label(roles.get(role)), "[" + ref + "](" + url + ")"].join(" | ") + " |");
    }
    for (const id of models.split(",")) {
      if (id !== "-" && !modelNames.has(id)) throw Error("Unknown model in contributors.tsv: " + id);
      if (isPrimary) {
        const name = isCommit ? "HyperEars" : login;
        if (!implementers.has(id)) implementers.set(id, []);
        implementers.get(id).push("[" + name + "](" + url + ")");
      }
      const identity = githubId + "/" + source + "/" + id;
      if (credits.has(identity)) throw Error("Duplicate contribution " + identity);
      credits.add(identity);
    }
  }
  for (const [title, models] of groups) {
    lines.push("## " + title, "", "| 型号 | 电量 | 模式 | 证据 | 适配方式 | 实现 |", "| --- | --- | --- | --- | --- | --- |");
    for (const { id, cells } of models) {
      if (!implementers.has(id)) throw Error("Missing implementation source for " + id);
      lines.push("| " + [...cells, implementers.get(id).join("、")].join(" | ") + " |");
    }
    lines.push("");
  }
  lines.push("## 识别与回退", "", "| 适配方式 | 连接时的行为 |", "| --- | --- |");
  for (const { name, note } of paths.values()) lines.push("| " + name + " | " + note + " |");
  lines.push("", "## 社区贡献与设备反馈", "",
    "首版适配作者见各型号的“实现”一栏。以下记录按贡献内容列出，问题反馈和维护包测试范围以原帖为准。", "",
    "| 设备 | 贡献者 | 内容 | 记录 |", "| --- | --- | --- | --- |", ...community, "");
  if (aliases.length) {
    lines.push("## 型号编号和搜索词", "",
      "部分搜索词会匹配到一个系列。请对照上方的证据等级确认具体型号的测试范围。", "",
      "| 品牌 | 目录条目 | 搜索词 |", "| --- | --- | --- |", ...aliases);
  }
  lines.push("", "## 分项复核记录", "",
    "每条记录只覆盖列出的功能。实机抓包用于核对协议，卡片操作和重连等体验以相应的测试反馈为准。“—”表示原记录未注明。", "",
    "| 型号 | 功能 | 复核范围 | 测试环境 | 测试提交 | 记录 |", "| --- | --- | --- | --- | --- | --- |");
  for (const row of records("docs/verification.tsv")) {
    if (!modelNames.has(row.id)) throw Error("Unknown model in verification.tsv " + row.id);
    if (!/^(-|[0-9a-f]{7,40})$/.test(row.commit)) throw Error("Invalid verification commit for " + row.id);
    missingEvidence.delete(row.id);
    const ref = row.commit === "-" ? "—" :
      "[" + row.commit + "](https://github.com/silverpoetry/HyperEars/commit/" + row.commit + ")";
    const environment = row.environment === "-" ? "—" : row.environment;
    lines.push("| " + [modelNames.get(row.id), row.feature, row.status, environment, ref, "[详情](" + row.source + ")"].join(" | ") + " |");
  }
  const sources = new Set();
  for (const { project, url, models, purpose } of records(resources + "/protocol-sources.tsv")) {
    if (!["source_protocol", "source_check", "source_behavior", "source_sdk", "source_model"].includes(purpose)) throw Error("Missing source purpose for " + project);
    label(purpose);
    const link = new URL(url);
    if (link.protocol !== "https:" || link.username || link.password) {
      throw Error("Expected a public HTTPS reference for " + project);
    }
    const ids = models.split(",");
    if (new Set(ids).size !== ids.length) throw Error("Duplicate model for " + project);
    for (const id of ids) {
      if (!modelNames.has(id)) throw Error("Unknown model in protocol-sources.tsv: " + id);
      const key = id + "/" + url;
      if (sources.has(key)) throw Error("Duplicate source for " + id + ": " + url);
      sources.add(key);
      missingSource.delete(id);
    }
  }
  if (missingSource.size) throw Error("Models missing public sources: " + [...missingSource].join(", "));
  if (missingEvidence.size) throw Error("Missing records in docs/verification.tsv: " + [...missingEvidence].join(", "));
  return lines.join("\n") + "\n";
}

if (path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) writeFileSync(output, renderCatalog());
