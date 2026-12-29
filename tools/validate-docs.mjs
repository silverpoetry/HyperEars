import {
  existsSync,
  readFileSync,
} from "node:fs";
import { execFileSync } from "node:child_process";
import path from "node:path";

import { renderCatalog } from "./compatibility.mjs";

const repositoryRoot = process.cwd();
const failures = [];
if (readFileSync("docs/models.md", "utf8").replaceAll("\r\n", "\n") !== renderCatalog()) {
  failures.push("docs/models.md is stale. Run node tools/compatibility.mjs");
}
const files = execFileSync("git", ["ls-files", "-z", "--cached", "--others", "--exclude-standard"], {
  encoding: "utf8",
}).split("\0").filter(Boolean).map((file) => path.join(repositoryRoot, file)).filter(existsSync);
const projectFiles = new Set(files);
const directories = new Set([repositoryRoot]);
for (const file of files) {
  for (let dir = path.dirname(file); !directories.has(dir); dir = path.dirname(dir)) {
    directories.add(dir);
  }
}

function relative(file) {
  return path.relative(repositoryRoot, file).replaceAll(path.sep, "/");
}

// Screen content uses the two theme scales defined in DirectoryPage.
const directory = "system-module/src/main/java/dev/hyperears/ui/about/";
for (const file of files) {
  const name = relative(file);
  if (!name.startsWith(directory) || !name.endsWith(".kt")) continue;
  const source = readFileSync(file, "utf8");
  if (/\b\d+(?:\.\d+)?\.sp\b|\bTextStyle\s*\(/.test(source)) {
    failures.push(name + " should use theme typography from DirectoryPage");
  }
  if (!["DirectoryPage.kt", "CompatibilityScreen.kt"].includes(path.basename(file)) &&
      source.includes("import androidx.compose.material3.Text")) {
    failures.push(name + " should use the shared Label, Paragraph or Link component");
  }
}

function githubHeadingSlugs(file) {
  const occurrences = new Map();
  const slugs = new Set();
  for (const line of readFileSync(file, "utf8").split(/\r?\n/)) {
    const heading = /^(#{1,6})\s+(.+?)\s*#*\s*$/.exec(line);
    if (heading == null) continue;
    const base = heading[2]
      .replace(/<[^>]*>/g, "")
      .replace(/!??\[([^\]]+)]\([^)]+\)/g, "$1")
      .replace(/`([^`]*)`/g, "$1")
      .toLowerCase()
      .trim()
      .replace(/[^\p{L}\p{N}\s_-]/gu, "")
      // GitHub keeps both spaces around removed punctuation, e.g. "vivo / iQOO" → "vivo--iqoo".
      .replace(/\s/g, "-");
    const occurrence = occurrences.get(base) ?? 0;
    occurrences.set(base, occurrence + 1);
    slugs.add(occurrence === 0 ? base : `${base}-${occurrence}`);
  }
  return slugs;
}

const markdownFiles = files.filter((file) => path.extname(file).toLowerCase() === ".md").sort();
const slugCache = new Map();

function checkLocalLink(source, rawTarget) {
  let target = rawTarget.trim();
  if (target.startsWith("<") && target.endsWith(">")) {
    target = target.slice(1, -1);
  }
  target = target.replace(/\s+["'][^"']*["']$/, "");
  if (target === "" || /^(https?:|mailto:|tel:|data:)/i.test(target)) return;

  const hashIndex = target.indexOf("#");
  const filePart = hashIndex >= 0 ? target.slice(0, hashIndex) : target;
  const anchor = hashIndex >= 0 ? target.slice(hashIndex + 1) : "";
  const destination = filePart === ""
    ? source
    : path.resolve(path.dirname(source), decodeURIComponent(filePart));

  if (!destination.startsWith(repositoryRoot + path.sep) && destination !== repositoryRoot) {
    failures.push(`${relative(source)}: link escapes repository: ${target}`);
    return;
  }
  if (directories.has(destination)) return;
  if (!projectFiles.has(destination)) {
    failures.push(`${relative(source)}: missing local target: ${target}`);
    return;
  }
  if (anchor === "") return;
  if (path.extname(destination).toLowerCase() !== ".md") return;

  const destinationSlugs = slugCache.get(destination) ?? githubHeadingSlugs(destination);
  slugCache.set(destination, destinationSlugs);
  const decodedAnchor = decodeURIComponent(anchor).toLowerCase();
  if (!destinationSlugs.has(decodedAnchor)) {
    failures.push(`${relative(source)}: missing heading anchor: ${target}`);
  }
}

for (const file of markdownFiles) {
  const markdown = readFileSync(file, "utf8");
  for (const match of markdown.matchAll(/!?\[[^\]]*]\(([^)]+)\)/g)) {
    checkLocalLink(file, match[1]);
  }
  for (const match of markdown.matchAll(/^\s*\[[^\]]+]:\s*(\S+)/gm)) {
    checkLocalLink(file, match[1]);
  }
}

const catalogPath = path.join(
  repositoryRoot,
  "integration/src/main/java/dev/hyperears/integration/ControlAppCatalog.kt",
);
const scopePath = path.join(
  repositoryRoot,
  "system-module/src/main/resources/META-INF/xposed/scope.list",
);
const controlAppDocumentPath = path.join(repositoryRoot, "docs/control-apps.md");
const manifestPath = path.join(repositoryRoot, "system-module/src/main/AndroidManifest.xml");
const legacyScopePath = path.join(repositoryRoot, "system-module/src/main/res/values/scopes.xml");
const catalogSource = readFileSync(catalogPath, "utf8");
const controlAppDocument = readFileSync(controlAppDocumentPath, "utf8").replaceAll("\\|", "|");
const controlAppPattern = /val\s+(\w+)\s*=\s*ControlAppSpec\(\s*packageName\s*=\s*"([^"]+)"\s*,\s*displayName\s*=\s*"([^"]+)"/gs;
const controlApps = [...catalogSource.matchAll(controlAppPattern)].map((match) => ({
  symbol: match[1],
  packageName: match[2],
  displayName: match[3],
}));
const coreScopes = new Set(["com.android.bluetooth", "com.milink.service", "com.xiaomi.bluetooth"]);
const declaredScopes = new Set(
  readFileSync(scopePath, "utf8").split(/\r?\n/).map((line) => line.trim()).filter(Boolean),
);
const queriesBlock = /<queries\b[^>]*>([\s\S]*?)<\/queries>/.exec(readFileSync(manifestPath, "utf8"))?.[1];
const legacyScopeBlock = /<string-array\b[^>]*name="xposed_scope"[^>]*>([\s\S]*?)<\/string-array>/
  .exec(readFileSync(legacyScopePath, "utf8"))?.[1];
const registrationsBlock = /val\s+all:\s*List<ControlAppSpec>\s*=\s*listOf\(([\s\S]*?)\n\s*\)/
  .exec(catalogSource)?.[1];
if (queriesBlock == null) failures.push("AndroidManifest.xml: missing package visibility declarations");
if (legacyScopeBlock == null) failures.push("scopes.xml: missing xposed_scope array");
if (registrationsBlock == null) failures.push("ControlAppCatalog: missing all registration list");
const visiblePackages = new Set(
  [...(queriesBlock ?? "").matchAll(/<package\b[^>]*android:name="([^"]+)"[^>]*\/>/g)]
    .map((match) => match[1]),
);
const legacyScopes = new Set(
  [...(legacyScopeBlock ?? "").matchAll(/<item>\s*([^<]+?)\s*<\/item>/g)].map((match) => match[1]),
);
const registrations = new Set((registrationsBlock ?? "").split(",").map((entry) => entry.trim()).filter(Boolean));
const adapterRoot = path.join(repositoryRoot, "integration/src/main/java") + path.sep;
const controllerReferences = new Set();
for (const file of files) {
  if (!file.startsWith(adapterRoot) || !file.endsWith(".kt") || file === catalogPath) continue;
  for (const match of readFileSync(file, "utf8").matchAll(/\bControlAppCatalog\.(\w+)/g)) {
    controllerReferences.add(match[1]);
  }
}

for (const app of controlApps) {
  if (!registrations.has(app.symbol)) {
    failures.push(`ControlAppCatalog.all: missing registration ${app.symbol}`);
  }
  if (!controlAppDocument.includes(`\`${app.packageName}\``)) {
    failures.push(`docs/control-apps.md: missing package ${app.packageName}`);
  }
  if (!controlAppDocument.includes(app.displayName)) {
    failures.push(`docs/control-apps.md: missing display name ${app.displayName}`);
  }
  if (!declaredScopes.has(app.packageName)) {
    failures.push(`scope.list: missing optional package ${app.packageName}`);
  }
  if (!legacyScopes.has(app.packageName)) {
    failures.push(`scopes.xml xposed_scope: missing optional package ${app.packageName}`);
  }
  if (!visiblePackages.has(app.packageName)) {
    failures.push(`AndroidManifest.xml queries: missing optional package ${app.packageName}`);
  }
  if (!controllerReferences.has(app.symbol)) {
    failures.push(`Adapter declarations: unused control app ${app.symbol}`);
  }
}

const catalogPackages = new Set(controlApps.map((app) => app.packageName));
const catalogSymbols = new Set(controlApps.map((app) => app.symbol));
for (const symbol of registrations) {
  if (!catalogSymbols.has(symbol)) failures.push(`ControlAppCatalog.all: unknown entry ${symbol}`);
}
for (const scope of legacyScopes) {
  if (!declaredScopes.has(scope)) failures.push(`scope.list: missing legacy scope ${scope}`);
}
for (const scope of declaredScopes) {
  if (!coreScopes.has(scope) && !catalogPackages.has(scope)) {
    failures.push(`ControlAppCatalog: missing scope entry ${scope}`);
  }
}
for (const coreScope of coreScopes) {
  if (!declaredScopes.has(coreScope)) {
    failures.push(`scope.list: missing core package ${coreScope}`);
  }
  if (!legacyScopes.has(coreScope)) failures.push(`scopes.xml xposed_scope: missing core package ${coreScope}`);
  if (!visiblePackages.has(coreScope)) failures.push(`AndroidManifest.xml queries: missing core package ${coreScope}`);
}

// Check provenance at review time. The app resolves bundled drawables without a runtime index.
const artwork = new Set();
const registry = readFileSync("docs/headset-artwork.md", "utf8");
for (const line of registry.split(/\r?\n/)) {
  const match = /^\|\s*\x60(headset_[a-z0-9_]{1,100})\x60\s*\|([^|]*)\|([^|]*)\|/.exec(line);
  if (!match) continue;
  const [, id, author, license] = match;
  if (artwork.has(id)) failures.push("Duplicate artwork entry: " + id);
  if (!author.trim() || !license.trim()) failures.push("Missing author or license: " + id);
  artwork.add(id);
}
const drawables = new Set();
for (const file of files) {
  const name = relative(file);
  if (!/^system-module\/src\/main\/res\/drawable[^/]*\/headset_/.test(name)) continue;
  const id = path.parse(name).name;
  if (!artwork.has(id)) failures.push(name + ": document author, source and distribution rights in docs/headset-artwork.md");
  const ext = path.extname(name);
  if (![".webp", ".png"].includes(ext) || name !== "system-module/src/main/res/drawable-nodpi/" + id + ext) {
    failures.push(name + ": expected bundled WebP or PNG artwork in drawable-nodpi");
    continue;
  }
  if (drawables.has(id)) failures.push(name + ": duplicate artwork name");
  drawables.add(id);
  const bytes = readFileSync(file);
  const webp = ext === ".webp" && bytes.length >= 30 && bytes.toString("ascii", 0, 4) === "RIFF" &&
    bytes.toString("ascii", 8, 16) === "WEBPVP8X" && bytes.readUInt32LE(4) + 8 === bytes.length &&
    (bytes[20] & 0x10) !== 0 && [24, 27].every(offset => bytes.readUIntLE(offset, 3) < 4096);
  const png = ext === ".png" && bytes.length >= 33 && bytes.toString("hex", 0, 8) === "89504e470d0a1a0a" &&
    bytes.toString("ascii", 12, 16) === "IHDR" &&
    [16, 20].every(offset => bytes.readUInt32BE(offset) >= 1 && bytes.readUInt32BE(offset) <= 4096);
  if (!webp && !png) failures.push(name + ": invalid transparent artwork or dimensions outside 1–4096 px");
}
for (const id of artwork) if (!drawables.has(id)) failures.push("Missing bundled artwork: " + id);
for (const file of files) {
  if (!relative(file).startsWith("integration/src/main/") || !file.endsWith(".kt")) continue;
  for (const [, id] of readFileSync(file, "utf8").matchAll(/HeadsetArtworkId\("([^"]+)"\)/g)) {
    if (!drawables.has(id)) failures.push(relative(file) + ": missing drawable " + id);
  }
}

// Android merges all values files into R. Keep screen labels independent of MiLink-only exports.
const moduleRoot = "system-module/src/main/";
const cardKeys = new Set();
const appUses = new Map();
const uiLabels = new Set();
for (const file of files) {
  const name = relative(file);
  if (!name.startsWith(moduleRoot) || !/\.(kt|java|xml)$/.test(name)) continue;
  const source = readFileSync(file, "utf8");
  for (const [, key] of source.matchAll(/\bcardText\(\s*"(\w+)"\s*\)/g)) {
    if (!name.startsWith(moduleRoot + "java/dev/hyperears/hook/")) {
      failures.push(name + ": use Android resources outside MiLink for " + key);
    }
    cardKeys.add(key);
  }
  if (name === moduleRoot + "res/values/strings.xml") {
    for (const [, kind, key] of source.matchAll(/<(string|plurals)\b[^>]*\bname="(\w+)"/g)) {
      uiLabels.add(kind + "." + key);
    }
  }
  for (const [, kind, key] of source.matchAll(/(?:(?<!android\.)\bR\.|@)(string|plurals)[./](\w+)/g)) {
    appUses.set(kind + "." + key, name);
  }
}
for (const file of files.filter(f => f.endsWith(path.sep + "card_strings.xml"))) {
  const keys = new Set([...readFileSync(file, "utf8").matchAll(/<string\b[^>]*\bname="(\w+)"/g)].map(m => m[1]));
  for (const key of cardKeys) if (!keys.has(key)) failures.push(`${relative(file)}: missing MiLink label ${key}`);
  for (const key of keys) {
    if (!cardKeys.has(key)) failures.push(`${relative(file)}: unused MiLink label ${key}`);
  }
}
for (const key of cardKeys) {
  const file = appUses.get("string." + key);
  if (file) failures.push(`${file}: Android UI uses MiLink-only label ${key}`);
}
for (const label of uiLabels) {
  if (!appUses.has(label)) failures.push("Unused Android UI label " + label);
}

if (failures.length > 0) {
  console.error(failures.join("\n"));
  process.exitCode = 1;
} else {
  console.log(
    `Documentation validation passed: ${markdownFiles.length} Markdown files, ` +
      `${controlApps.length} control applications.`,
  );
}
