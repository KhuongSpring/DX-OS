// @ts-check
// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0

// The general documents (route /docs): what DX-OS is, how it is built, who uses it. The documents for the people who
// build, connect and run it are the second workspace, sidebars-developers.js (route /developers).
/** @type {import('@docusaurus/plugin-content-docs').SidebarsConfig} */
const sidebars = {
  docs: [
    'intro',
    'hinh-anh',
    {
      type: 'category',
      label: 'Giới thiệu',
      collapsed: false,
      items: ['tai-lieu/tinh-nang', 'tai-lieu/thuat-ngu'],
    },
    {
      type: 'category',
      label: 'Hướng dẫn theo vai',
      collapsed: false,
      items: ['huong-dan/nguoi-nop', 'huong-dan/nguoi-xu-ly', 'huong-dan/agent-cua-ban'],
    },
    {
      type: 'category',
      label: 'Kiến trúc',
      collapsed: false,
      items: ['tai-lieu/kien-truc'],
    },
    {
      type: 'category',
      label: 'Tham chiếu',
      collapsed: false,
      items: ['evidence-matrix', 'dependencies'],
    },
    {
      type: 'category',
      label: 'Mẫu tài liệu theo phase',
      collapsed: true,
      items: [
        'templates/index',
        'templates/overview',
        'templates/plan',
        'templates/checklist',
        'templates/test-plan',
        'templates/tradeoffs-risks',
      ],
    },
  ],
};

export default sidebars;
