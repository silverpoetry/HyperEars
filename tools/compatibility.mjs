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
  const lines = [
    "# 耳机型号速查", "",
    "这里与 HyperEars「关于 → 兼容性」共用一份清单。搜索耳机名称或[型号编号](#型号编号和搜索词)，查看支持的电量显示和模式。", "",
    "点“证据”查看协议来源，或查阅[分项复核记录](#分项复核记录)，了解实际测试过的功能。“原版实测”表示贡献者测试过原版，维护版改动仍待复核。详见[兼容性说明](compatibility.md)。", "",
    "<!-- Generated with node tools/compatibility.mjs -->", "",
  ];
  const modelNames = new Map();
  const missingEvidence = new Set();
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
    names.add(identity);
    if (!["HEADPHONES", "TWS", "MIXED"].includes(form)) throw Error("Invalid form " + id);
    if (!groups.has(title)) groups.set(title, []);
    const proof = "[" + label(labels.get(evidence)) + "](" + source + ")";
    groups.get(title).push("| " + [name, label(labels.get(battery)), label(controls), proof].join(" | ") + " |");
    const terms = row.aliases.split("|").filter(term =>
      term !== "-" && !name.toLowerCase().includes(term.toLowerCase()),
    );
    if (terms.length) aliases.push("| " + [title, name, terms.join("、")].join(" | ") + " |");
  }
  for (const [title, models] of groups) {
    lines.push("## " + title, "", "| 型号 | 电量 | 模式 | 证据 |", "| --- | --- | --- | --- |", ...models, "");
  }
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
  const contributors = records(resources + "/contributors.tsv");
  const credits = new Set();
  for (const { login, work, pull, models } of contributors) {
    if (!/^[A-Za-z0-9-]+$/.test(login) || !/^(-|[1-9]\d*)$/.test(pull)) {
      throw Error("Invalid contributor or PR for " + login);
    }
    const identity = login.toLowerCase() + "/" + pull;
    if (credits.has(identity)) throw Error("Duplicate contribution " + identity);
    credits.add(identity);
    display(work);
    if (models === "-") continue;
    if (pull === "-") throw Error("Model contribution needs a source PR: " + login);
    for (const id of models.split(",")) {
      if (!modelNames.has(id)) throw Error("Unknown model in contributors.tsv: " + id);
    }
  }
  if (missingEvidence.size) throw Error("Missing records in docs/verification.tsv: " + [...missingEvidence].join(", "));
  return lines.join("\n") + "\n";
}

if (path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) writeFileSync(output, renderCatalog());
