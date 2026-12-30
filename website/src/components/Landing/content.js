// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// Text of the landing page in both languages. A part between asterisks is shown with the gradient.

export const REPO = 'https://github.com/KhuongSpring/DX-OS';
export const INSTALL_COMMAND =
  'curl -fsSL https://github.com/KhuongSpring/DX-OS/releases/latest/download/dxos-install.sh | bash';

export const content = {
  vi: {
    meta: {
      title: 'DX-OS: đổi nghiệp vụ là đổi tệp, không đổi mã',
      description:
        'DX-OS là lõi nguồn mở dựng cơ sở dữ liệu, tài khoản, API, quy trình duyệt và giao diện từ một tệp mô hình.',
    },
    hero: {
      eyebrow: 'Lõi nguồn mở · Apache-2.0',
      title: 'Đổi nghiệp vụ là *đổi một tệp*, không đổi mã.',
      lead:
        'Khai báo nghiệp vụ trong một tệp mô hình. DX-OS dựng cơ sở dữ liệu, tài khoản và vai, API có phân quyền, quy trình duyệt và giao diện. Phần dùng chung làm một lần, mọi nghiệp vụ dùng lại.',
      demo: 'Chạy thử',
      start: 'Bắt đầu nhanh',
      copy: 'Chép',
      copied: 'Đã chép',
      float1: '1 tệp → cả hệ thống',
      float2: 'Không sửa mã lõi',
      appInbox: 'Hộp việc',
      appLoan: 'Mượn thiết bị',
      appStats: 'Thống kê',
      appHead: 'Chờ thủ kho duyệt',
      pending: 'Chờ duyệt',
      approve: 'Duyệt',
      approved: 'Đã duyệt',
      marquee: 'Lắp từ phần mềm nguồn mở nguyên bản, giấy phép được OSI công nhận',
    },
    why: {
      kicker: 'Vì sao',
      title: 'Mỗi nghiệp vụ mới không nên *dựng lại từ đầu*',
      lead: 'Ai cũng có quy trình giống nhau: một người gửi, một người xem xét, duyệt hoặc trả lại, và mọi bước để lại dấu vết.',
      cards: [
        {tag: 'Nỗi đau', h: 'Làm lại phần nền mỗi lần', p: 'Đăng nhập, phân quyền, lưu tệp, luồng duyệt: mỗi ứng dụng mới lại tự dựng, tốn công và dễ sai.'},
        {tag: 'Cách giải', h: 'Một lõi dùng chung', p: 'DX-OS làm phần nền đó một lần, thành lõi không giao diện, không gắn với nghiệp vụ nào.'},
        {tag: 'Lợi ích', h: 'Đổi nghiệp vụ là đổi tệp', p: 'Người triển khai chỉ mô tả nghiệp vụ trong tệp mô hình; không viết lại mã, không dựng lại hệ thống.'},
      ],
    },
    how: {
      kicker: 'Cách hoạt động',
      title: 'Ba bước từ *ý tưởng* đến hệ thống chạy',
      steps: [
        {h: 'Khai báo', p: 'Viết hoặc chọn một tệp mô hình: hồ sơ, vai, quyền, quy trình. Hoặc kể bằng lời để AI soạn bản nháp.'},
        {h: 'Áp dụng', p: 'Xem kế hoạch và mức rủi ro rồi áp dụng. Lõi dựng bảng dữ liệu, vai, API và quy trình, ghi lại từng bước.'},
        {h: 'Dùng', p: 'Người dùng làm việc trên giao diện dựng từ chính tệp đó. Mọi thay đổi để lại lịch sử và được báo ra ngoài.'},
      ],
    },
    features: {
      kicker: 'Tính năng',
      title: 'Đủ đồ dùng để *tin cậy* ngay từ đầu',
      lead: 'Phần khó và dễ quên của một hệ thống hồ sơ đã có sẵn trong lõi.',
      tiles: [
        {h: 'Một tệp dựng cả hệ thống', p: 'Bảng dữ liệu, tài khoản, vai, quy trình, màn hình và tài liệu API đều sinh từ tệp mô hình. Đổi nghiệp vụ khi đang chạy: xem trước tác động, giữ nguyên dữ liệu cũ, quay về được phiên bản trước.'},
        {h: 'Quy trình, quyền không lách được', p: 'Trạng thái chỉ đổi qua quy trình. Không ai tự duyệt hồ sơ của mình. Mỗi người chỉ thấy phần việc của mình.'},
        {h: 'Lịch sử không sửa lén được', p: 'Ai sửa, xóa hoặc chèn một dòng thì một lệnh chỉ ra đúng dòng đó.'},
        {h: 'Nối với hệ thống khác', p: 'Mọi thay đổi báo ra ngoài bằng webhook có chữ ký, gửi lại khi bên nhận lỗi. Mỗi mô hình có tài liệu API riêng, tự đổi theo mô hình. Đăng nhập một lần qua Keycloak.'},
        {h: 'Trợ lý nghiệp vụ tại chỗ', p: 'Mô hình AI do đội tự huấn luyện, chạy trên CPU ngay trong bản cài, gợi ý cách điền kèm căn cứ.'},
        {h: 'Cài bằng hai lệnh', p: 'Chạy trên một máy bằng Docker, dữ liệu không rời máy. Có sẵn sao lưu mã hóa, quét mã độc cho tệp đính kèm và giám sát.'},
        {h: 'In PDF, nhập bảng tính, lưu trữ', p: 'In giấy tờ tiếng Việt từ hồ sơ, nhập từ CSV không trùng, lưu trữ hồ sơ cũ sang kho lạnh truy vấn bằng DuckDB.'},
      ],
    },
    ai: {
      kicker: 'Trí tuệ nhân tạo',
      title: 'AI soạn, *người quyết định*',
      lead: 'Kể nhu cầu bằng lời, hoặc nối trợ lý AI của chính mình. AI chỉ lưu được bản nháp; quyền áp dụng luôn thuộc về người.',
      points: [
        {h: 'Soạn mô hình bằng lời', p: 'AI hỏi lại chỗ thiếu, tự kiểm tệp và lưu thành bản nháp.'},
        {h: 'Dùng Agent của bạn qua MCP', p: 'Nối trợ lý trên máy mình để hỏi về hồ sơ bạn xem được, ở loại đã mở cho Agent; nó chỉ đọc hồ sơ, và bạn ngắt được bất cứ lúc nào.'},
        {h: 'Xem lại rồi mới áp dụng', p: 'Tóm tắt bằng lời, sơ đồ quy trình, ma trận quyền và tác động lên dữ liệu; một lượt AI rà độc lập.'},
        {h: 'AI là tùy chọn', p: 'Không cấu hình dịch vụ AI thì nền tảng vẫn chạy đủ.'},
      ],
      chat: {
        u1: 'Cần quy trình mượn thiết bị: sinh viên gửi, thủ kho duyệt.',
        a1: 'Tôi hỏi lại hai điều: thiết bị có cần trả đúng hạn không, và ai được xem toàn bộ danh sách?',
        u2: 'Có hạn trả. Chỉ thủ kho xem toàn bộ.',
        draft: 'Bản nháp đã lưu, chờ bạn xem lại',
        flow: ['Soạn bởi AI', 'AI rà', 'Bạn xem lại', 'Bạn áp dụng'],
      },
    },
    numbers: ['bản phát hành', 'mẫu nghiệp vụ có sẵn', 'dịch vụ nguồn mở nguyên bản', 'hồ sơ mẫu chỉ bằng một lệnh'],
    demo: {
      kicker: 'Dùng thử',
      title: 'Một lệnh chạy thử, *đăng nhập là thấy*',
      h: 'Một cửa sinh viên',
      p: 'Hồ sơ mẫu ở nhiều trạng thái, đã có việc đang chạy. Làm theo hướng dẫn chạy thử để đi hết một vòng nộp, xử lý, duyệt và in.',
      script: 'Hướng dẫn chạy thử',
      roles: [
        {n: 'Sinh viên', s: 'Nộp hồ sơ', u: 'judge_student', a: 'S'},
        {n: 'Cán bộ', s: 'Xử lý hồ sơ của một phòng', u: 'judge_officer', a: 'O'},
        {n: 'Người giám sát', s: 'Đọc mọi hồ sơ, thống kê', u: 'judge_supervisor', a: 'G'},
      ],
    },
    evidence: {
      kicker: 'Kiểm chứng được',
      title: 'Không chỉ nói: *tự kiểm* từng điều',
      lead: 'Mỗi tính năng đối chiếu với bài kiểm của nó, kèm lệnh chạy lại và giới hạn đã biết.',
      cards: [
        {h: 'Ma trận bằng chứng', p: 'Mức hoàn thiện, bài kiểm và lệnh chạy lại.', to: '/docs/evidence-matrix'},
        {h: 'Thành phần nguồn mở', p: 'Từng thành phần được chọn, giấy phép và lý do.', to: '/docs/dependencies'},
        {h: 'Việc tồn đọng', p: 'Việc chưa làm và giới hạn đã biết.', to: 'https://github.com/KhuongSpring/DX-OS/blob/main/docs/dynamic-core/BACKLOG.md'},
        {h: 'Kiểm tự động', p: 'Kết quả các lượt kiểm trên mỗi pull request.', to: 'https://github.com/KhuongSpring/DX-OS/actions'},
      ],
    },
    band: {
      title: 'Sẵn sàng *thử với nghiệp vụ của bạn*?',
      p: 'Cài bằng hai lệnh, chọn một mẫu có sẵn, rồi sửa tệp để thành nghiệp vụ của bạn.',
      start: 'Bắt đầu nhanh',
      dev: 'Dành cho nhà phát triển',
      source: 'Xem mã nguồn',
    },
  },
  en: {
    meta: {
      title: 'DX-OS: change the business by changing a file, not the code',
      description:
        'DX-OS is an open-source core that builds the database, accounts, API, approval workflow and interface from one model file.',
    },
    hero: {
      eyebrow: 'Open-source core · Apache-2.0',
      title: 'Change the business by *changing a file*, not the code.',
      lead:
        'Declare the business in one model file. DX-OS builds the database, accounts and roles, a permissioned API, the approval workflow and the interface. The shared part is built once and reused by every business.',
      demo: 'Try it out',
      start: 'Quick start',
      copy: 'Copy',
      copied: 'Copied',
      float1: '1 file → the whole system',
      float2: 'No core code changes',
      appInbox: 'Inbox',
      appLoan: 'Equipment loans',
      appStats: 'Statistics',
      appHead: 'Waiting for the keeper',
      pending: 'Pending',
      approve: 'Approve',
      approved: 'Approved',
      marquee: 'Assembled from unmodified open-source software under OSI-approved licences',
    },
    why: {
      kicker: 'Why',
      title: 'A new business should not be *built from scratch*',
      lead: 'Everyone has the same process: one person sends, another reviews, approves or returns, and every step leaves a trace.',
      cards: [
        {tag: 'The pain', h: 'Rebuilding the base every time', p: 'Sign-in, permissions, file storage, approval flow: every new application builds them again, at a cost and with mistakes.'},
        {tag: 'The fix', h: 'One shared core', p: 'DX-OS builds that base once, as a core with no interface and no tie to any business.'},
        {tag: 'The gain', h: 'Change the business, change a file', p: 'The deployer only describes the business in a model file; no code is rewritten and no system rebuilt.'},
      ],
    },
    how: {
      kicker: 'How it works',
      title: 'Three steps from an *idea* to a running system',
      steps: [
        {h: 'Declare', p: 'Write or pick a model file: records, roles, permissions, workflow. Or tell it in words and let AI draft it.'},
        {h: 'Apply', p: 'See the plan and the risk, then apply. The core builds tables, roles, API and workflow, and logs each step.'},
        {h: 'Use', p: 'People work on an interface built from that same file. Every change leaves a history and is reported outside.'},
      ],
    },
    features: {
      kicker: 'Features',
      title: 'Everything you need to be *trusted* from day one',
      lead: 'The hard and easy-to-forget parts of a records system are already in the core.',
      tiles: [
        {h: 'One file builds the whole system', p: 'Tables, accounts, roles, workflow, screens and API docs all come from the model file. Change the business while it runs: preview the impact, keep old data, roll back to the previous version.'},
        {h: 'Workflow and permissions that hold', p: 'A status changes only through the workflow. Nobody approves their own record. Everyone sees only their own work.'},
        {h: 'History that cannot be quietly edited', p: 'If anyone edits, deletes or inserts a row, one command points to exactly that row.'},
        {h: 'Connects to other systems', p: 'Every change is reported outside by a signed webhook, retried when the receiver fails. Each model has its own API docs that follow the model. Single sign-on through Keycloak.'},
        {h: 'A business assistant on site', p: 'An AI model the team trained itself, running on CPU inside the install, suggests how to fill in a record with its grounds.'},
        {h: 'Two commands to install', p: 'Runs on one machine with Docker and the data never leaves it. Encrypted backup, attachment malware scanning and monitoring are built in.'},
        {h: 'PDF print, spreadsheet import, archive', p: 'Vietnamese PDF documents from records, duplicate-free CSV import, old records archived to cold storage you can query with DuckDB.'},
      ],
    },
    ai: {
      kicker: 'Artificial intelligence',
      title: 'AI drafts, *people decide*',
      lead: 'Tell it what you need in words, or connect your own AI assistant. AI can only save a draft; applying always belongs to a person.',
      points: [
        {h: 'Draft a model in words', p: 'The AI asks about what is missing, checks the file and saves it as a draft.'},
        {h: 'Use your own Agent over MCP', p: 'Connect the assistant on your machine to ask about the records you can see, of the types opened to agents; it only reads records, and you can cut it off at any time.'},
        {h: 'Review first, then apply', p: 'A plain-language summary, the workflow diagram, the permission matrix and the effect on data; plus an independent AI review.'},
        {h: 'AI is optional', p: 'Without an AI service configured the platform still runs in full.'},
      ],
      chat: {
        u1: 'I need an equipment loan process: students send, the keeper approves.',
        a1: 'Two questions: must the equipment be returned on time, and who may see the whole list?',
        u2: 'Yes, there is a due date. Only the keeper sees everything.',
        draft: 'Draft saved, waiting for your review',
        flow: ['Drafted by AI', 'AI review', 'You review', 'You apply'],
      },
    },
    numbers: ['releases', 'ready-made business templates', 'unmodified open-source services', 'sample records from one command'],
    demo: {
      kicker: 'Try it',
      title: 'A live instance, *sign in and see*',
      h: 'Student one-stop service',
      p: 'Sample records in many states, work already running. Follow the demo guide to go through one full round of submit, process, approve and print.',
      script: 'Demo guide',
      roles: [
        {n: 'Student', s: 'Submits a record', u: 'judge_student', a: 'S'},
        {n: 'Officer', s: 'Processes the records of one department', u: 'judge_officer', a: 'O'},
        {n: 'Supervisor', s: 'Reads every record, statistics', u: 'judge_supervisor', a: 'G'},
      ],
    },
    evidence: {
      kicker: 'Verifiable',
      title: 'Not just words: *check each claim*',
      lead: 'Each feature is matched with its test, with the command to run it again and its known limits.',
      cards: [
        {h: 'Evidence matrix', p: 'Maturity, tests and the command to rerun them.', to: '/docs/evidence-matrix'},
        {h: 'Open-source components', p: 'Each component chosen, its licence and the reason.', to: '/docs/dependencies'},
        {h: 'Backlog', p: 'What is not done yet and the known limits.', to: 'https://github.com/KhuongSpring/DX-OS/blob/main/docs/dynamic-core/BACKLOG.md'},
        {h: 'Automated checks', p: 'The result of the checks on every pull request.', to: 'https://github.com/KhuongSpring/DX-OS/actions'},
      ],
    },
    band: {
      title: 'Ready to *try it on your business*?',
      p: 'Install with two commands, pick a ready-made template, then edit the file to make it yours.',
      start: 'Quick start',
      dev: 'For developers',
      source: 'View the source',
    },
  },
};
