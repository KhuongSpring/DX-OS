// @ts-check
// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import {themes as prismThemes} from 'prism-react-renderer';
import dxDocs from './src/remark/dx-docs.js';

/** @type {import('@docusaurus/types').Config} */
const config = {
  title: 'DX-OS Docs',
  tagline: 'Tài liệu của DX-OS: lõi dựng ứng dụng từ một tệp mô hình khai báo',
  favicon: 'img/favicon.svg',

  future: {
    v4: true,
  },

  url: 'https://khuongspring.github.io',
  baseUrl: '/DX-OS/',
  organizationName: 'KhuongSpring',
  projectName: 'DX-OS',

  onBrokenLinks: 'throw',
  onBrokenAnchors: 'throw',
  markdown: {
    format: 'detect',
    hooks: {
      onBrokenMarkdownLinks: 'throw',
    },
  },

  i18n: {
    defaultLocale: 'vi',
    locales: ['vi', 'en'],
    localeConfigs: {
      vi: {label: 'Tiếng Việt', htmlLang: 'vi'},
      en: {label: 'English', htmlLang: 'en'},
    },
  },

  themes: [
    [
      '@easyops-cn/docusaurus-search-local',
      {
        // The index is built at build time and searched in the browser; no outside service is called.
        hashed: true,
        language: ['vi', 'en'],
        indexDocs: true,
        indexBlog: false,
        indexPages: false,
        docsRouteBasePath: ['/docs', '/developers/docs'],
        docsDir: ['docs', 'developers'],
        highlightSearchTermsOnTargetPage: true,
        explicitSearchResultPath: true,
      },
    ],
  ],

  plugins: [
    [
      // The second workspace: the documents for the people who build, connect and run DX-OS.
      '@docusaurus/plugin-content-docs',
      {
        id: 'developers',
        path: 'developers',
        routeBasePath: 'developers/docs',
        sidebarPath: './sidebars-developers.js',
        beforeDefaultRemarkPlugins: [dxDocs],
        editUrl: 'https://github.com/KhuongSpring/DX-OS/edit/Khuong/main/website/',
      },
    ],
  ],

  clientModules: [require.resolve('./src/clientModules/section.js')],

  presets: [
    [
      'classic',
      /** @type {import('@docusaurus/preset-classic').Options} */
      ({
        docs: {
          sidebarPath: './sidebars.js',
          routeBasePath: 'docs',
          beforeDefaultRemarkPlugins: [dxDocs],
          editUrl: 'https://github.com/KhuongSpring/DX-OS/edit/Khuong/main/website/',
        },
        blog: false,
        theme: {
          customCss: ['./src/css/custom.css', './src/css/docs.css'],
        },
      }),
    ],
  ],

  themeConfig:
    /** @type {import('@docusaurus/preset-classic').ThemeConfig} */
    ({
      image: 'img/banner.png',
      colorMode: {
        respectPrefersColorScheme: true,
      },
      navbar: {
        title: 'DX-OS',
        logo: {alt: 'DX-OS', src: 'img/logo.svg'},
        items: [
          // The header of the site: the pages of the product, the general documents and the way into the developer area.
          {to: '/tinh-nang', label: 'Tính năng', position: 'left', className: 'dx-nav-site'},
          {to: '/cach-hoat-dong', label: 'Cách hoạt động', position: 'left', className: 'dx-nav-site'},
          {type: 'doc', docId: 'intro', position: 'left', label: 'Tài liệu', activeBaseRegex: '^/(en/)?docs', className: 'dx-nav-site'},
          {
            type: 'dropdown',
            label: 'Nhà phát triển',
            position: 'left',
            to: '/developers/',
            className: 'dx-nav-site',
            items: [
              {label: 'Tổng quan', to: '/developers/'},
              {label: 'Bắt đầu nhanh', to: '/developers/docs/bat-dau-nhanh'},
              {label: 'Tài liệu API', to: '/developers/docs/api'},
              {label: 'Webhook', to: '/developers/docs/webhook'},
              {label: 'Môi trường thử', to: '/developers/docs/trinh-dien'},
              {label: 'Changelog', to: '/developers/docs/changelog'},
            ],
          },
          // The header inside the developer area, as the developer sites of other products have their own.
          {to: '/developers/', label: 'Tổng quan', position: 'left', className: 'dx-nav-dev', activeBaseRegex: '^/(en/)?developers/?$'},
          {to: '/developers/docs/', label: 'Tài liệu', position: 'left', className: 'dx-nav-dev', activeBaseRegex: '^/(en/)?developers/docs'},
          {to: '/developers/docs/api', label: 'Tài liệu API', position: 'left', className: 'dx-nav-dev'},
          {to: '/developers/docs/webhook', label: 'Webhook', position: 'left', className: 'dx-nav-dev'},
          {to: '/developers/docs/trinh-dien', label: 'Môi trường thử', position: 'left', className: 'dx-nav-dev'},
          {to: '/developers/docs/changelog', label: 'Changelog', position: 'left', className: 'dx-nav-dev'},
          {to: '/', label: 'DX-OS', position: 'right', className: 'dx-nav-dev'},
          {type: 'custom-localeSwitch', position: 'right'},
          {href: 'https://github.com/KhuongSpring/DX-OS', label: 'Mã nguồn', position: 'right'},
          {href: 'https://github.com/KhuongSpring/DX-OS/releases', label: 'Releases', position: 'right'},
        ],
      },
      footer: {
        style: 'dark',
        links: [
          {
            title: 'Dự án',
            items: [
              {label: 'Repository', href: 'https://github.com/KhuongSpring/DX-OS'},
              {label: 'Releases', href: 'https://github.com/KhuongSpring/DX-OS/releases'},
              {label: 'Issues', href: 'https://github.com/KhuongSpring/DX-OS/issues'},
            ],
          },
          {
            title: 'Trong repository',
            items: [
              {label: 'README', href: 'https://github.com/KhuongSpring/DX-OS#readme'},
              {label: 'ARCHITECTURE', href: 'https://github.com/KhuongSpring/DX-OS/blob/main/ARCHITECTURE.md'},
              {label: 'CHANGELOG', href: 'https://github.com/KhuongSpring/DX-OS/blob/main/CHANGELOG.md'},
              {label: 'LICENSE (Apache-2.0)', href: 'https://github.com/KhuongSpring/DX-OS/blob/main/LICENSE'},
              {label: 'NOTICE', href: 'https://github.com/KhuongSpring/DX-OS/blob/main/NOTICE'},
              {label: 'DEPENDENCIES', href: 'https://github.com/KhuongSpring/DX-OS/blob/main/DEPENDENCIES.txt'},
            ],
          },
        ],
        copyright: 'DX-OS, giấy phép Apache-2.0. Trường CNTT và Truyền thông, Đại học Công nghiệp Hà Nội.',
      },
      prism: {
        theme: prismThemes.github,
        darkTheme: prismThemes.dracula,
        additionalLanguages: ['bash', 'java', 'yaml', 'sql', 'json'],
      },
    }),
};

export default config;
