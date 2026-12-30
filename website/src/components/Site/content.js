// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// Text of the pages beside the home page, in both languages. The statements come from docs/01_start/FEATURES.md,
// ARCHITECTURE.md and the developer documents. A part between asterisks is
// shown with the gradient.
const REPO = 'https://github.com/KhuongSpring/DX-OS';

export const features = {
  vi: {
    meta: {title: 'Tính năng | DX-OS', description: 'Những gì DX-OS làm được, gom theo năm nhóm.'},
    hero: {
      eyebrow: 'Tính năng',
      title: 'Từ một tệp đến một hệ thống *chạy được*.',
      lead: 'Hồ sơ, bảng dữ liệu, tài khoản, vai, màn hình, API và quy trình duyệt đều dựng từ tệp mô hình. Đây là năm nhóm việc DX-OS làm được.',
      buttons: [{label: 'Danh sách đầy đủ', to: '/docs/tai-lieu/tinh-nang'}, {label: 'Chạy thử', to: '/developers/docs/trinh-dien'}],
    },
    more: 'Xem chi tiết',
    groupsTitle: {kicker: 'Năm nhóm', title: 'Làm được gì, *gọn trong một trang*'},
    groups: [
      {no: '01', h: 'Khai báo mô hình', p: 'Khai báo nghiệp vụ trong một tệp, không viết mã.', items: ['Mã hồ sơ dễ đọc', 'Quy tắc dữ liệu trong tệp', 'Quy trình tùy biến', 'Đổi nghiệp vụ khi đã có dữ liệu'], to: '/docs/tai-lieu/tinh-nang#khai-báo-mô-hình'},
      {no: '02', h: 'Soạn bằng lời', p: 'Nói cần gì, AI soạn bản nháp để quản trị viên xem lại.', items: ['Mô tả bằng lời', 'Dùng trợ lý AI của mình', 'Xem lại rồi mới áp dụng', 'AI là tùy chọn'], to: '/docs/tai-lieu/tinh-nang#soạn-mô-hình-không-cần-viết-tệp'},
      {no: '03', h: 'Quyền và dấu vết', p: 'Ai làm gì đều có dấu vết, không sửa được.', items: ['Phân quyền đến từng dòng', 'Lịch sử chống sửa', 'Danh mục dữ liệu', 'Lưu trữ hồ sơ cũ'], to: '/docs/tai-lieu/tinh-nang#quyền-và-dấu-vết'},
      {no: '04', h: 'Nối với bên ngoài', p: 'Báo ra ngoài, mở cho ứng dụng khác, nhận dữ liệu vào.', items: ['Webhook có chữ ký', 'API cho ứng dụng ngoài', 'Nhập từ bảng tính', 'Số đo thiết bị qua MQTT', 'In giấy tờ PDF'], to: '/docs/tai-lieu/tinh-nang#mở-rộng-và-kết-nối'},
      {no: '05', h: 'Dùng và vận hành', p: 'Cài một lệnh, dùng thử ngay, vận hành đơn giản.', items: ['Hộp việc tự cập nhật', 'Tìm và xuất danh sách', 'Dùng thử một lệnh', 'Sao lưu và quét mã độc', 'Đăng nhập một lần'], to: '/docs/tai-lieu/tinh-nang#dùng-và-vận-hành'},
    ],
    templates: {kicker: 'Mười hai mẫu có sẵn', title: 'Chọn ngay ở *bảng điều khiển*', items: ['Một cửa sinh viên', 'Hỗ trợ kỹ thuật', 'Sự cố thiết bị', 'Đặt phòng', 'Cấp quyền CNTT', 'Mượn thiết bị', 'Ghi chú', 'Sổ tài sản', 'Đặt lịch khám', 'Đổi trả hàng', 'Đề nghị mua sắm', 'Xin nghỉ phép']},
    band: {title: 'Muốn xem *chạy thật*?', p: 'Một lệnh dựng bản chạy thử với tài khoản và hồ sơ mẫu.', buttons: [{label: 'Chạy thử', to: '/developers/docs/trinh-dien'}, {label: 'Cách hoạt động', to: '/cach-hoat-dong'}, {label: 'Mã nguồn', href: REPO}]},
  },
  en: {
    meta: {title: 'Features | DX-OS', description: 'What DX-OS can do, in five groups.'},
    hero: {
      eyebrow: 'Features',
      title: 'From one file to a system that *runs*.',
      lead: 'Records, data tables, accounts, roles, screens, the API and the approval workflow are all built from a model file. These are the five groups of what DX-OS can do.',
      buttons: [{label: 'Full list', to: '/docs/tai-lieu/tinh-nang'}, {label: 'Try it', to: '/developers/docs/trinh-dien'}],
    },
    more: 'See the details',
    groupsTitle: {kicker: 'Five groups', title: 'What it can do, *on one page*'},
    groups: [
      {no: '01', h: 'Declare a model', p: 'Declare the business in one file, with no code.', items: ['Readable record codes', 'Data rules in the file', 'Customizable workflows', 'Change the business with data in place'], to: '/docs/tai-lieu/tinh-nang#khai-báo-mô-hình'},
      {no: '02', h: 'Write in words', p: 'Say what you need; the AI writes a draft for the administrator to review.', items: ['Describe it in words', 'Use your own AI assistant', 'Review before applying', 'AI is optional'], to: '/docs/tai-lieu/tinh-nang#soạn-mô-hình-không-cần-viết-tệp'},
      {no: '03', h: 'Permissions and traces', p: 'Who did what is traced, and the trace cannot be edited.', items: ['Row-level permissions', 'Tamper-evident history', 'Data catalog', 'Archiving old records'], to: '/docs/tai-lieu/tinh-nang#quyền-và-dấu-vết'},
      {no: '04', h: 'Connect outward', p: 'Report outward, open to other applications, take data in.', items: ['Signed webhooks', 'API for outside applications', 'Import from a spreadsheet', 'Device readings over MQTT', 'Print PDF papers'], to: '/docs/tai-lieu/tinh-nang#mở-rộng-và-kết-nối'},
      {no: '05', h: 'Use and operate', p: 'One command to install, try it at once, simple to operate.', items: ['An inbox that updates itself', 'Search and export lists', 'Try it with one command', 'Backups and malware scanning', 'Single sign-on'], to: '/docs/tai-lieu/tinh-nang#dùng-và-vận-hành'},
    ],
    templates: {kicker: 'Twelve ready templates', title: 'Pick them in *the control panel*', items: ['One-stop service', 'Technical support', 'Equipment incident', 'Room booking', 'IT access', 'Equipment loan', 'Notes', 'Asset register', 'Appointment booking', 'Returns', 'Purchase request', 'Leave request']},
    band: {title: 'Want to see it *run*?', p: 'One command builds a trial with sample accounts and records.', buttons: [{label: 'Try it', to: '/developers/docs/trinh-dien'}, {label: 'How it works', to: '/cach-hoat-dong'}, {label: 'Source code', href: REPO}]},
  },
};

export const how = {
  vi: {
    meta: {title: 'Cách hoạt động | DX-OS', description: 'Ba tầng của DX-OS và đường đi từ một tệp mô hình đến hệ thống chạy được.'},
    hero: {
      eyebrow: 'Cách hoạt động',
      title: 'Lõi không có giao diện. *Mọi thứ qua API.*',
      lead: 'DX-OS chia ba tầng: lõi chỉ phục vụ API, giao diện đọc mô tả của lõi, và nghiệp vụ chỉ là một tệp mô hình. Mã lõi không chứa tên thực thể, vai hay luồng của một lĩnh vực.',
      buttons: [{label: 'Đọc kiến trúc', to: '/docs/tai-lieu/kien-truc'}, {label: 'Chạy thử', to: '/developers/docs/trinh-dien'}],
    },
    layersTitle: {kicker: 'Ba tầng', title: 'Mỗi tầng một *việc*'},
    layers: [
      {name: 'Tầng 1: lõi', p: 'Không có giao diện, không có trang nào do đội viết; mọi thứ qua API. Dùng nguyên bản Keycloak (định danh), APISIX (cổng API), PostgreSQL và SeaweedFS (dữ liệu), Flowable (quy trình).'},
      {name: 'Tầng 2: giao diện và công cụ', p: 'Giao diện đọc mô tả của lõi, cùng portal, màn hình giám sát, trợ lý nghiệp vụ, dịch vụ để AI soạn mô hình và Agent của mỗi người đọc hồ sơ, và lệnh dxos.'},
      {name: 'Tầng 3: nghiệp vụ', p: 'Chỉ là tệp mô hình, không có mã. Đổi nghiệp vụ là đổi tệp.'},
    ],
    stepsTitle: {kicker: 'Áp dụng một mô hình', title: 'Từ tệp đến *hệ thống chạy*'},
    steps: [
      {h: 'Xem trước', p: 'Một lệnh cho biết sẽ đổi gì, ở ba mức an toàn, di chuyển dữ liệu hoặc mất dữ liệu; không đổi bảng hay bản ghi nào.', code: 'dxos plan'},
      {h: 'Áp dụng', p: 'Mô hình đi qua một đường duy nhất, từ hệ thống rỗng hay từ phiên bản đang chạy.', code: 'dxos apply'},
      {h: 'Lõi dựng', p: 'Bảng dữ liệu, vai trong Keycloak, API có phân quyền từng dòng, quy trình và giao diện.'},
      {h: 'Dùng và đổi tiếp', p: 'Người dùng đăng nhập là thấy việc; đổi nghiệp vụ lần sau cũng đi qua xem trước.'},
    ],
    partsTitle: {kicker: 'Thành phần', title: 'Dùng nguyên bản *nguồn mở*'},
    parts: [
      {h: 'Keycloak', p: 'Giữ tài khoản, mật khẩu và vai; đăng nhập một lần.'},
      {h: 'Apache APISIX', p: 'Cổng API: kiểm token ở biên và giới hạn tốc độ.'},
      {h: 'PostgreSQL', p: 'Dữ liệu hồ sơ, được cơ sở dữ liệu kiểm ràng buộc.'},
      {h: 'Flowable', p: 'Động cơ quy trình nhúng trong dịch vụ lõi.'},
      {h: 'SeaweedFS', p: 'Kho tệp đính kèm, tệp lớn tải bằng liên kết có hạn.'},
      {h: 'ClamAV', p: 'Quét mã độc cho tệp đính kèm, bật bằng một lệnh.'},
    ],
    band: {title: 'Đọc *kiến trúc đầy đủ*', p: 'Module backend, định danh và token, cách áp dụng một mô hình.', buttons: [{label: 'Kiến trúc', to: '/docs/tai-lieu/kien-truc'}, {label: 'Tính năng', to: '/tinh-nang'}, {label: 'Mã nguồn', href: REPO}]},
  },
  en: {
    meta: {title: 'How it works | DX-OS', description: 'The three tiers of DX-OS and the path from a model file to a running system.'},
    hero: {
      eyebrow: 'How it works',
      title: 'The core has no interface. *Everything goes through the API.*',
      lead: 'DX-OS has three tiers: the core serves only the API, interfaces read the description the core gives, and the business is just a model file. The core code holds no entity, role or flow of a field.',
      buttons: [{label: 'Read the architecture', to: '/docs/tai-lieu/kien-truc'}, {label: 'Try it', to: '/developers/docs/trinh-dien'}],
    },
    layersTitle: {kicker: 'Three tiers', title: 'One *job* for each tier'},
    layers: [
      {name: 'Tier 1: the core', p: 'No interface and no page written by the team; everything goes through the API. It uses Keycloak (identity), APISIX (API gateway), PostgreSQL and SeaweedFS (data) and Flowable (workflow) as they are.'},
      {name: 'Tier 2: interfaces and tools', p: 'The interface reads the description of the core, with the portal, the monitoring screen, the business assistant, the service through which AI drafts models and personal agents read records, and the dxos command.'},
      {name: 'Tier 3: the business', p: 'Just a model file, no code. Changing the business means changing the file.'},
    ],
    stepsTitle: {kicker: 'Applying a model', title: 'From a file to *a running system*'},
    steps: [
      {h: 'Preview', p: 'One command tells what will change, at three levels: safe, data migration or data loss; no table or record is changed.', code: 'dxos plan'},
      {h: 'Apply', p: 'A model goes through one single path, from an empty system or from the running version.', code: 'dxos apply'},
      {h: 'The core builds', p: 'The data tables, the roles in Keycloak, the API with row-level permissions, the workflow and the interface.'},
      {h: 'Use and change again', p: 'Users sign in and see their work; the next change of the business goes through the preview too.'},
    ],
    partsTitle: {kicker: 'Components', title: '*Open source*, used as it is'},
    parts: [
      {h: 'Keycloak', p: 'Holds accounts, passwords and roles; single sign-on.'},
      {h: 'Apache APISIX', p: 'The API gateway: checks the token at the edge and limits the rate.'},
      {h: 'PostgreSQL', p: 'The record data, with constraints checked by the database.'},
      {h: 'Flowable', p: 'The workflow engine embedded in the core service.'},
      {h: 'SeaweedFS', p: 'The store of attachments; large files are downloaded through a link with a limited life.'},
      {h: 'ClamAV', p: 'Scans attachments for malware, turned on with one command.'},
    ],
    band: {title: 'Read *the full architecture*', p: 'The backend modules, identity and tokens, how a model is applied.', buttons: [{label: 'Architecture', to: '/docs/tai-lieu/kien-truc'}, {label: 'Features', to: '/tinh-nang'}, {label: 'Source code', href: REPO}]},
  },
};

const SNIPPET_BASE = 'http://localhost:9080';
const CURL = `# 1. Lấy token bằng client của tài khoản máy
TOKEN=$(curl -s "${SNIPPET_BASE}/realms/dxos/protocol/openid-connect/token" \\
  -d grant_type=client_credentials \\
  -d client_id="$DXOS_REQUESTER_CLIENT_ID" \\
  --data-urlencode client_secret="$DXOS_REQUESTER_CLIENT_SECRET" | jq -r .access_token)

# 2. Tạo một hồ sơ
curl -s -X POST "${SNIPPET_BASE}/api/v1/data/order_approval/order_request" \\
  -H "Authorization: Bearer $TOKEN" \\
  -H "Idempotency-Key: don-0001" \\
  -H "Content-Type: application/json" \\
  -d '{"title": "Mua 10 màn hình", "amount": 50000000}'`;
const PYTHON = `import os
import requests

base = os.environ["DXOS_BASE_URL"]
token = requests.post(
    f"{base}/realms/dxos/protocol/openid-connect/token",
    data={
        "grant_type": "client_credentials",
        "client_id": os.environ["DXOS_REQUESTER_CLIENT_ID"],
        "client_secret": os.environ["DXOS_REQUESTER_CLIENT_SECRET"],
    },
).json()["access_token"]

response = requests.post(
    f"{base}/api/v1/data/order_approval/order_request",
    headers={"Authorization": f"Bearer {token}", "Idempotency-Key": "don-0001"},
    json={"title": "Mua 10 màn hình", "amount": 50000000},
)
print(response.status_code, response.json()["data"]["id"])`;
const NODE = `const base = process.env.DXOS_BASE_URL;

const token = (await (await fetch(\`\${base}/realms/dxos/protocol/openid-connect/token\`, {
  method: "POST",
  body: new URLSearchParams({
    grant_type: "client_credentials",
    client_id: process.env.DXOS_REQUESTER_CLIENT_ID,
    client_secret: process.env.DXOS_REQUESTER_CLIENT_SECRET,
  }),
})).json()).access_token;

const response = await fetch(\`\${base}/api/v1/data/order_approval/order_request\`, {
  method: "POST",
  headers: {
    Authorization: \`Bearer \${token}\`,
    "Idempotency-Key": "don-0001",
    "Content-Type": "application/json",
  },
  body: JSON.stringify({ title: "Mua 10 màn hình", amount: 50000000 }),
});
console.log(response.status, (await response.json()).data.id);`;

export const developers = {
  vi: {
    meta: {title: 'Nhà phát triển | DX-OS', description: 'Nối ứng dụng của bạn vào DX-OS: API có phân quyền, webhook có chữ ký, ví dụ chạy được.'},
    hero: {
      eyebrow: 'Nhà phát triển',
      title: 'Khai báo mô hình. *Nhận về API có phân quyền.*',
      lead: 'DX-OS dựng cơ sở dữ liệu, tài khoản, quy trình và API từ một tệp mô hình. Ứng dụng của bạn nối vào bằng tài khoản máy, gọi API bằng token và nhận báo bằng webhook có chữ ký.',
      buttons: [{label: 'Bắt đầu nhanh', to: '/developers/docs/bat-dau-nhanh'}, {label: 'Xem tài liệu', to: '/developers/docs/'}, {label: 'Môi trường thử', to: '/developers/docs/trinh-dien'}],
    },
    quick: {kicker: 'Bắt đầu', title: 'Từ cài đặt đến *lần gọi API đầu tiên*'},
    steps: [
      {h: 'Cài DX-OS', p: 'Một lệnh cài; chạy bản chạy thử để có sẵn mô hình và tài khoản.', code: 'dxos start'},
      {h: 'Áp dụng mô hình', p: 'Xem trước thay đổi rồi áp dụng tệp mô hình của ứng dụng.', code: 'dxos apply'},
      {h: 'Cấp client cho ứng dụng', p: 'Mỗi vai một client; khóa ghi vào .env của ứng dụng.', code: 'dxos connect <mô hình> --role <VAI>'},
      {h: 'Gọi API', p: 'Lấy token rồi gọi dữ liệu và hành động của quy trình.', code: 'POST /api/v1/data/{mô hình}/{thực thể}'},
    ],
    codeName: 'Tạo một hồ sơ',
    tabs: [{label: 'curl', code: CURL}, {label: 'Python', code: PYTHON}, {label: 'Node.js', code: NODE}],
    apiTitle: {kicker: 'API', title: 'Một API, *nhiều nhóm việc*'},
    api: [
      {h: 'Dữ liệu và quy trình', p: 'Danh sách, tạo, xem, sửa, xóa và hành động của quy trình; lọc, sắp xếp, phân trang và khóa chống gửi trùng.', tag: '/api/v1/data/{model}/{entity}', to: '/developers/docs/du-lieu'},
      {h: 'Quản lý mô hình', p: 'Xem trước, áp dụng, quay về phiên bản trước và bản nháp mô hình.', tag: '/api/v1/models', to: '/developers/docs/api'},
      {h: 'Tài liệu OpenAPI', p: 'Mỗi mô hình đang chạy có đặc tả OpenAPI riêng; lõi có một đặc tả chung.', tag: '/api/v1/meta/models/{model}/openapi', to: '/developers/docs/api'},
      {h: 'Webhook', p: 'Mọi thay đổi của hồ sơ báo ra địa chỉ web, có chữ ký HMAC-SHA256 và gửi lại khi lỗi.', tag: 'X-Dxos-Signature', to: '/developers/docs/tich-hop'},
      {h: 'Báo cáo', p: 'Truy vấn báo cáo bằng tài khoản chỉ đọc, không đủ quyền để sửa dữ liệu.', tag: 'report_ro', to: '/developers/docs/bao-cao'},
      {h: 'Trợ lý AI soạn mô hình', p: 'Dịch vụ soạn mô hình bằng lời, kết quả là bản nháp để quản trị viên xem lại.', tag: '/api/v1/model-drafts', to: '/developers/docs/tri-tue-nhan-tao'},
    ],
    howTitle: {kicker: 'Nối vào ứng dụng của bạn', title: 'Ba cách, *chọn theo ứng dụng*'},
    how: [
      {h: 'Tài khoản máy', p: 'Backend của bạn gọi API bằng client cấp cho từng vai. Phù hợp nhất cho ứng dụng đã có người dùng và cơ sở dữ liệu riêng.', to: '/developers/docs/noi-ung-dung'},
      {h: 'Tài khoản DX-OS cho từng người', p: 'Mỗi người dùng có tài khoản trong Keycloak và đăng nhập vào giao diện của DX-OS.', to: '/developers/docs/noi-ung-dung'},
      {h: 'Hệ định danh sẵn có', p: 'Keycloak có thể liên kết LDAP, OIDC hoặc SAML; DX-OS không kèm cấu hình hay bài kiểm riêng cho việc này.', to: '/developers/docs/noi-ung-dung'},
    ],
    securityTitle: {kicker: 'An toàn', title: 'Bảo mật *từ cổng vào*'},
    security: [
      {h: 'Token do Keycloak cấp', p: 'Cổng API kiểm token ở biên; không có token hợp lệ thì không vào được.'},
      {h: 'Mỗi client một vai', p: 'Ứng dụng ngoài đăng ký với đúng một vai, nên chỉ làm được việc của vai đó.'},
      {h: 'Phân quyền đến từng dòng', p: 'Mỗi vai chỉ thấy và sửa hồ sơ của mình, của đơn vị mình hoặc được giao cho mình.'},
      {h: 'Webhook có chữ ký', p: 'Chữ ký HMAC-SHA256 trên nguyên văn nội dung; bên nhận tính lại rồi so.'},
      {h: 'Giới hạn tốc độ', p: 'Gọi quá ngưỡng thì nhận 429 kèm Retry-After.'},
      {h: 'Khóa chống gửi trùng', p: 'Cùng khóa và cùng nội dung thì trả lại câu trả lời lần đầu, không làm lại.'},
    ],
    faqTitle: {kicker: 'Hỏi nhanh', title: 'Câu hỏi *thường gặp*'},
    faq: [
      {q: 'Ứng dụng của tôi cần sửa gì để nối vào?', a: 'Thêm client vào .env bằng dxos connect, lấy token trước mỗi lần gọi và gọi API. Ứng dụng không đổi cơ sở dữ liệu của nó.'},
      {q: 'Token sống bao lâu?', a: 'Khoảng 300 giây; lấy token mới khi sắp hết hạn.'},
      {q: 'Gửi trùng một yêu cầu thì sao?', a: 'Gửi header Idempotency-Key; cùng khóa và cùng nội dung thì nhận lại câu trả lời lần đầu.'},
      {q: 'Làm sao biết hồ sơ vừa đổi?', a: 'Dùng webhook, hoặc hỏi lại API theo định kỳ; xem trang Webhook trong tài liệu.'},
    ],
    band: {title: 'Sẵn sàng *nối ứng dụng*?', p: 'Bắt đầu từ ví dụ nhỏ nhất, hoặc đọc thẳng tài liệu.', buttons: [{label: 'Bắt đầu nhanh', to: '/developers/docs/bat-dau-nhanh'}, {label: 'Tài liệu', to: '/developers/docs/'}, {label: 'Chạy thử', to: '/developers/docs/trinh-dien'}]},
  },
  en: {
    meta: {title: 'Developers | DX-OS', description: 'Connect your application to DX-OS: an API with permissions, signed webhooks, working examples.'},
    hero: {
      eyebrow: 'Developers',
      title: 'Declare a model. *Get an API with permissions.*',
      lead: 'DX-OS builds the database, accounts, workflow and API from one model file. Your application connects with a machine account, calls the API with a token and gets told through signed webhooks.',
      buttons: [{label: 'Quick start', to: '/developers/docs/bat-dau-nhanh'}, {label: 'Read the docs', to: '/developers/docs/'}, {label: 'Try it', to: '/developers/docs/trinh-dien'}],
    },
    quick: {kicker: 'Start', title: 'From install to *your first API call*'},
    steps: [
      {h: 'Install DX-OS', p: 'One command to install; run the trial to have a model and accounts ready.', code: 'dxos start'},
      {h: 'Apply the model', p: 'Preview the change, then apply the model file of the application.', code: 'dxos apply'},
      {h: 'Give the application a client', p: 'One client for each role; the keys are written to the .env of the application.', code: 'dxos connect <model> --role <ROLE>'},
      {h: 'Call the API', p: 'Get a token, then call the data and the actions of the workflow.', code: 'POST /api/v1/data/{model}/{entity}'},
    ],
    codeName: 'Create a record',
    tabs: [{label: 'curl', code: CURL.replace('# 1. Lấy token bằng client của tài khoản máy', '# 1. Get a token with the client of the machine account').replace('# 2. Tạo một hồ sơ', '# 2. Create a record').replace('Mua 10 màn hình', 'Buy 10 monitors')}, {label: 'Python', code: PYTHON.replace('Mua 10 màn hình', 'Buy 10 monitors')}, {label: 'Node.js', code: NODE.replace('Mua 10 màn hình', 'Buy 10 monitors')}],
    apiTitle: {kicker: 'API', title: 'One API, *several kinds of work*'},
    api: [
      {h: 'Data and workflow', p: 'List, create, read, edit, delete and the actions of the workflow; filter, sort, page and the key against duplicates.', tag: '/api/v1/data/{model}/{entity}', to: '/developers/docs/du-lieu'},
      {h: 'Model management', p: 'Preview, apply, go back to the previous version, and model drafts.', tag: '/api/v1/models', to: '/developers/docs/api'},
      {h: 'OpenAPI documents', p: 'Each running model has its own OpenAPI document; the core has a common one.', tag: '/api/v1/meta/models/{model}/openapi', to: '/developers/docs/api'},
      {h: 'Webhook', p: 'Every change of a record is reported to a web address, signed with HMAC-SHA256 and sent again on failure.', tag: 'X-Dxos-Signature', to: '/developers/docs/tich-hop'},
      {h: 'Reports', p: 'Query reports with a read-only account that cannot change the data.', tag: 'report_ro', to: '/developers/docs/bao-cao'},
      {h: 'AI model-authoring assistant', p: 'A service that writes models from words; the result is a draft for the administrator to review.', tag: '/api/v1/model-drafts', to: '/developers/docs/tri-tue-nhan-tao'},
    ],
    howTitle: {kicker: 'Connect your application', title: 'Three ways, *by the application*'},
    how: [
      {h: 'A machine account', p: 'Your backend calls the API with the client given for each role. The best fit for an application that already has its own users and database.', to: '/developers/docs/noi-ung-dung'},
      {h: 'A DX-OS account for each person', p: 'Each user has an account in Keycloak and signs in to the interface of DX-OS.', to: '/developers/docs/noi-ung-dung'},
      {h: 'An identity system you already have', p: 'Keycloak can link LDAP, OIDC or SAML; DX-OS ships no configuration or test of its own for this.', to: '/developers/docs/noi-ung-dung'},
    ],
    securityTitle: {kicker: 'Safety', title: 'Security *from the gate*'},
    security: [
      {h: 'Tokens issued by Keycloak', p: 'The API gateway checks the token at the edge; without a valid token nothing gets in.'},
      {h: 'One role for each client', p: 'An outside application registers with exactly one role, so it can do only what that role does.'},
      {h: 'Row-level permissions', p: 'Each role sees and edits only its own records, its unit’s, or those assigned to it.'},
      {h: 'Signed webhooks', p: 'An HMAC-SHA256 signature over the exact body; the receiver computes it again and compares.'},
      {h: 'Rate limit', p: 'Calling past the limit returns 429 with Retry-After.'},
      {h: 'A key against duplicates', p: 'The same key with the same body returns the first answer and does nothing again.'},
    ],
    faqTitle: {kicker: 'Quick answers', title: 'Frequently *asked*'},
    faq: [
      {q: 'What must my application change to connect?', a: 'Add the client to .env with dxos connect, get a token before calls and call the API. The application does not change its own database.'},
      {q: 'How long does a token live?', a: 'About 300 seconds; get a new token when it is about to expire.'},
      {q: 'What if a request is sent twice?', a: 'Send the Idempotency-Key header; the same key with the same body gets the first answer back.'},
      {q: 'How do I know a record has just changed?', a: 'Use a webhook, or ask the API now and then; see the Webhook page in the docs.'},
    ],
    band: {title: 'Ready to *connect an application*?', p: 'Start from the smallest example, or read the docs right away.', buttons: [{label: 'Quick start', to: '/developers/docs/bat-dau-nhanh'}, {label: 'Docs', to: '/developers/docs/'}, {label: 'Try it', to: '/developers/docs/trinh-dien'}]},
  },
};
