// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// Copies the product documents of the repository into the two workspaces of the site before every build: the general
// documents into website/docs/tai-lieu/ (route /docs/tai-lieu/<page>) and the developer documents into
// website/developers/tai-lieu/ (route /developers/docs/<page>). Their English versions (docs/en/, such as
// docs/en/03_integrate/API_EN.md) go to website/i18n/en/.../tai-lieu/ of the same workspace.
// The files in docs/ stay the only source; the copies are not committed.
// A link to another published document becomes a link inside the site, a link to any other file or folder
// of the repository becomes a link to it on GitHub, and a link to something that does not exist fails the run.
// An image kept under website/docs/ is shown from there.
// A page with no English version opens in Vietnamese on the English site.
// An English heading gets the id of the Vietnamese heading at the same place, and the links of the English pages are
// rewritten to match, so that a link to an anchor of a translated page works from the pages of both languages.
import {existsSync, mkdirSync, readFileSync, rmSync, statSync, writeFileSync} from 'node:fs';
import {dirname, join, posix, relative, resolve, sep} from 'node:path';
import {fileURLToPath} from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
// Where each workspace keeps its generated pages, and the plugin folder that holds their English versions.
const WORKSPACES = {
  docs: {dir: join(root, 'website', 'docs', 'tai-lieu'), english: join(root, 'website', 'i18n', 'en', 'docusaurus-plugin-content-docs', 'current', 'tai-lieu'), base: 'website/docs/tai-lieu'},
  developers: {dir: join(root, 'website', 'developers', 'tai-lieu'), english: join(root, 'website', 'i18n', 'en', 'docusaurus-plugin-content-docs-developers', 'current', 'tai-lieu'), base: 'website/developers/tai-lieu'},
};
const github = 'https://github.com/KhuongSpring/DX-OS';
const branch = 'main';

// Repository path -> name of the page, its label in the sidebar and its label in the English sidebar.
export const DOCS = {
  'docs/01_start/FEATURES.md': {page: 'tinh-nang', label: 'Tính năng', en: 'Features'},
  'docs/01_start/QUICKSTART.md': {page: 'bat-dau-nhanh', label: 'Bắt đầu nhanh', en: 'Quick start'},
  'docs/01_start/CONNECT.md': {page: 'noi-ung-dung', label: 'Nối ứng dụng vào DX-OS', en: 'Connect your application'},
  'docs/02_build/MODEL.md': {page: 'viet-mo-hinh', label: 'Viết tệp mô hình', en: 'Writing a model file'},
  'docs/03_integrate/README.md': {page: 'tich-hop-ung-dung', label: 'Tích hợp ứng dụng của bạn', en: 'Integrating your application'},
  'docs/03_integrate/EXTENSIONS.md': {page: 'mo-rong', label: 'Viết phần mở rộng', en: 'Writing extensions'},
  'docs/03_integrate/INTEGRATIONS.md': {page: 'tich-hop', label: 'DX-OS báo ra hệ thống ngoài', en: 'DX-OS reports to outside systems'},
  'docs/03_integrate/AUTH.md': {page: 'xac-thuc', label: 'Xác thực', en: 'Authentication'},
  'docs/03_integrate/API.md': {page: 'api', label: 'API', en: 'API'},
  'docs/03_integrate/DATA.md': {page: 'du-lieu', label: 'API dữ liệu', en: 'Data API'},
  'docs/03_integrate/ERRORS.md': {page: 'ma-loi', label: 'Mã lỗi và giới hạn tốc độ', en: 'Error codes and rate limits'},
  'docs/03_integrate/WEBHOOK.md': {page: 'webhook', label: 'Nhận webhook', en: 'Receiving webhooks'},
  'docs/03_integrate/CLIENT_LIBRARIES.md': {page: 'thu-vien-client', label: 'Sinh thư viện client', en: 'Generate a client library'},
  'docs/03_integrate/REPORTING.md': {page: 'bao-cao', label: 'Kết nối công cụ báo cáo', en: 'Connecting a reporting tool'},
  'docs/02_build/AI.md': {page: 'tri-tue-nhan-tao', label: 'Trí tuệ nhân tạo', en: 'Artificial intelligence'},
  'docs/04_operate/DEPLOY.md': {page: 'trien-khai', label: 'Triển khai lên máy chủ', en: 'Deploy to a server'},
  'docs/04_operate/OPERATIONS.md': {page: 'van-hanh', label: 'Cài đặt và vận hành', en: 'Install and operations'},
  'docs/04_operate/STORAGE.md': {page: 'luu-tep', label: 'Kho tệp đính kèm', en: 'Attachment storage'},
  'docs/04_operate/SIZING.md': {page: 'cau-hinh-va-tai', label: 'Cấu hình và tải đồng thời', en: 'Sizing and concurrent load'},
  'docs/04_operate/MONITORING.md': {page: 'giam-sat', label: 'Giám sát và nhật ký', en: 'Monitoring and logs'},
  'ARCHITECTURE.md': {page: 'kien-truc', label: 'Kiến trúc', en: 'Architecture'},
  'docs/04_operate/COMPATIBILITY.md': {page: 'tuong-thich', label: 'Tương thích giữa các bản', en: 'Compatibility between versions'},
  'docs/01_start/DEMO.md': {page: 'trinh-dien', label: 'Chạy thử', en: 'Try it out'},
  'docs/01_start/GLOSSARY.md': {page: 'thuat-ngu', label: 'Thuật ngữ', en: 'Glossary'},
  'docs/01_start/FAQ.md': {page: 'hoi-dap', label: 'Câu hỏi thường gặp', en: 'Frequently asked questions'},
  // The changelog has no English version; both languages show the Vietnamese text under a line that says so.
  'CHANGELOG.md': {
    page: 'changelog',
    label: 'Changelog',
    en: 'Changelog',
    notice: '> [!NOTE]\n> Changelog chỉ có tiếng Việt.\n> The changelog is in Vietnamese only.\n\n',
  },
};

// The pages about the project itself are general documents; every other page is for the people who build, connect
// and run DX-OS and belongs to the developer workspace.
const GENERAL = new Set(['tinh-nang', 'kien-truc', 'thuat-ngu']);
for (const doc of Object.values(DOCS)) doc.workspace = GENERAL.has(doc.page) ? 'docs' : 'developers';

// The route of a generated page.
const routeOf = (doc) => (doc.workspace === 'docs' ? `/docs/tai-lieu/${doc.page}` : `/developers/docs/${doc.page}`);

// docs/03_integrate/API.md -> docs/en/03_integrate/API_EN.md, and ARCHITECTURE.md -> docs/en/ARCHITECTURE_EN.md
const englishOf = (source) =>
  source.startsWith('docs/') ? `docs/en/${source.slice('docs/'.length).replace(/\.md$/, '_EN.md')}` : `docs/en/${source.replace(/\.md$/, '_EN.md')}`;
// docs/en/03_integrate/API_EN.md -> docs/03_integrate/API.md, and docs/en/ARCHITECTURE_EN.md -> ARCHITECTURE.md
const vietnameseOf = (source) => {
  if (!source.startsWith('docs/en/')) return source;
  const original = source.slice('docs/en/'.length).replace(/_EN\.md$/, '.md');
  return DOCS[`docs/${original}`] ? `docs/${original}` : DOCS[original] ? original : source;
};
const hasEnglish = (source) => existsSync(join(root, ...englishOf(source).split('/')));

const problems = [];

// The anchor a heading gets: lower case, only letters, marks, numbers, hyphens and underscores, spaces as hyphens,
// and -1, -2 for a heading that repeats.
function slugsOf(text) {
  const seen = new Map();
  const found = [];
  let fence = null;
  for (const line of text.split('\n')) {
    const mark = line.match(/^\s*(`{3,}|~{3,})/);
    if (mark) {
      if (fence === null) fence = mark[1][0];
      else if (mark[1][0] === fence) fence = null;
      continue;
    }
    const heading = fence === null ? line.match(/^(#{1,6})\s+(.*?)\s*(\{#[^}]+\})?\s*$/) : null;
    if (!heading) continue;
    const base = heading[2].replace(/[`*]/g, '').toLowerCase().replace(/[^\p{L}\p{M}\p{N}\p{Pc} -]/gu, '').replace(/ /g, '-');
    const count = seen.get(base) ?? 0;
    seen.set(base, count + 1);
    found.push({level: heading[1].length, slug: count === 0 ? base : `${base}-${count}`});
  }
  return found;
}

// English anchor -> the Vietnamese anchor at the same place, for each document that has an English version.
const anchors = new Map();

// The text of a document outside its fenced code blocks, handed to `convert` piece by piece.
function outsideFences(text, convert) {
  let fence = null;
  return text
    .split('\n')
    .map((line) => {
      const mark = line.match(/^\s*(`{3,}|~{3,})/);
      if (mark) {
        if (fence === null) fence = mark[1][0];
        else if (mark[1][0] === fence) fence = null;
        return line;
      }
      return fence === null ? convert(line) : line;
    })
    .join('\n');
}

// The repository path a relative link points to, or null for an address, an anchor and the like.
function repoPathOf(source, href) {
  if (/^([a-z][a-z0-9+.-]*:|#|\/\/)/i.test(href)) return null;
  const [path] = href.split('#');
  return posix.normalize(posix.join(posix.dirname(source), decodeURI(path))).replace(/\/$/, '');
}

// The document a link points to, whether it names the Vietnamese file or the English one, or undefined.
function publishedAt(repoPath) {
  return DOCS[repoPath] ?? DOCS[vietnameseOf(repoPath)];
}

function target(source, href) {
  const repoPath = repoPathOf(source, href);
  if (repoPath === null) return href;
  const anchor = href.split('#')[1];
  // A link to a heading of an English document goes to the id that the heading was given, the Vietnamese one.
  const headings = repoPath.startsWith('docs/en/') ? anchors.get(vietnameseOf(repoPath)) : undefined;
  const mapped = headings?.get(anchor);
  if (headings !== undefined && anchor !== undefined && mapped === undefined)
    problems.push(`${source}: the link ${href} names no heading of ${repoPath}`);
  const hash = anchor === undefined ? '' : `#${mapped ?? anchor}`;
  const doc = publishedAt(repoPath);
  // A page is reached by its route, which holds in both languages: a Vietnamese page that the English site does not
  // translate opens in Vietnamese there, and a link written as a file name could not be followed to a translated page.
  if (doc) return `${routeOf(doc)}${hash}`;
  const absolute = join(root, ...repoPath.split('/'));
  if (!existsSync(absolute)) {
    problems.push(`${source}: the link ${href} points to ${repoPath}, which does not exist`);
    return href;
  }
  const kind = statSync(absolute).isDirectory() ? 'tree' : 'blob';
  return `${github}/${kind}/${branch}/${repoPath}${hash}`;
}

// A link written with a file name as its text reads as the title of the page it now leads to.
function convert(source, text, english = false, base = WORKSPACES.docs.base) {
  return outsideFences(text, (line) =>
    line.replace(/(!?)\[([^\]]*)\]\(([^)\s]+)\)/g, (_, bang, label, href) => {
      if (english && href.startsWith('#')) {
        const mapped = anchors.get(vietnameseOf(source))?.get(href.slice(1));
        return `${bang}[${label}](${mapped === undefined ? href : `#${mapped}`})`;
      }
      const repoPath = repoPathOf(source, href);
      if (bang && repoPath !== null && repoPath.startsWith('website/docs/') && existsSync(join(root, ...repoPath.split('/')))) {
        // The Vietnamese pages sit beside the images; the English ones are kept elsewhere and name them through the site alias.
        return english ? `![${label}](@site/${repoPath.slice('website/'.length)})` : `![${label}](${posix.relative(base, repoPath)})`;
      }
      const doc = repoPath !== null ? publishedAt(repoPath) : undefined;
      const named = doc !== undefined && /^`[^`]*\.md`$/.test(label);
      return `${bang}[${named ? (english ? doc.en : doc.label) : label}](${target(source, href)})`;
    }),
  );
}

function frontMatter(label, position, edit, slug) {
  return ['---', `sidebar_label: ${label}`, `sidebar_position: ${position}`, ...(slug ? [`slug: ${slug}`] : []), `custom_edit_url: ${github}/edit/Khuong/main/${edit}`, '---', '', ''].join('\n');
}

// The English document with each heading below the title given the id of the Vietnamese heading at the same place.
function withHeadingIds(source, english) {
  const vietnamese = slugsOf(readFileSync(join(root, ...source.split('/')), 'utf8'));
  const own = slugsOf(english);
  if (vietnamese.length !== own.length || vietnamese.some((heading, i) => heading.level !== own[i].level)) {
    problems.push(`${englishOf(source)}: the headings differ from ${source}, so the anchors cannot be matched`);
    return english;
  }
  anchors.set(source, new Map(own.map((heading, i) => [heading.slug, vietnamese[i].slug])));
  let index = -1;
  let fence = null;
  return english
    .split('\n')
    .map((line) => {
      const mark = line.match(/^\s*(`{3,}|~{3,})/);
      if (mark) {
        if (fence === null) fence = mark[1][0];
        else if (mark[1][0] === fence) fence = null;
        return line;
      }
      const heading = fence === null ? line.match(/^(#{1,6})\s+(.*?)\s*(\{#[^}]+\})?\s*$/) : null;
      if (!heading) return line;
      index++;
      // The title of the page is read from the first heading, which keeps no id.
      return heading[1].length === 1 ? line : `${heading[1]} ${heading[2]} {#${vietnamese[index].slug}}`;
    })
    .join('\n');
}

// The English documents, read first because the links of every page may point into them.
const englishText = new Map();
for (const source of Object.keys(DOCS)) {
  if (hasEnglish(source)) englishText.set(source, withHeadingIds(source, readFileSync(join(root, ...englishOf(source).split('/')), 'utf8')));
}

for (const {dir, english} of Object.values(WORKSPACES)) {
  rmSync(dir, {recursive: true, force: true});
  rmSync(english, {recursive: true, force: true});
  mkdirSync(dir, {recursive: true});
  mkdirSync(english, {recursive: true});
}
// A note after the title of a page: the first heading stays first so that the page keeps its title.
const insertNotice = (body, notice) => (notice ? body.replace(/^(# .*\n\n)/, `$1${notice}`) : body);
let position = 1;
let translated = 0;
for (const [source, doc] of Object.entries(DOCS)) {
  const {page, label, en, workspace} = doc;
  const {dir, english: englishDir, base} = WORKSPACES[workspace];
  // A developer page is reached at /developers/docs/<page> although its file sits in the tai-lieu folder.
  const slug = workspace === 'developers' ? `/${page}` : undefined;
  const body = convert(source, readFileSync(join(root, ...source.split('/')), 'utf8'), false, base);
  writeFileSync(join(dir, `${page}.md`), frontMatter(label, position, source, slug) + insertNotice(body, doc.notice));
  if (englishText.has(source)) {
    const englishSource = englishOf(source);
    writeFileSync(join(englishDir, `${page}.md`), frontMatter(en, position, englishSource, slug) + convert(englishSource, englishText.get(source), true, base));
    translated++;
  }
  position++;
}

if (problems.length > 0) {
  console.error(problems.join('\n'));
  process.exit(1);
}
console.log(
  `sync-docs: ${Object.keys(DOCS).length} documents copied to ${Object.values(WORKSPACES).map((w) => relative(root, w.dir).split(sep).join('/')).join(' and ')}, ${translated} English versions`,
);
