<template>
  <div class="x-showcase">
    <div class="xs-title">{{ $t('qa.ai.showcase.title') }}</div>

    <div class="xs-section">
      <div class="xs-label">FileCard.List</div>
      <FileCard.List :items="files" size="small" />
    </div>

    <div class="xs-section">
      <div class="xs-label">Folder</div>
      <Folder :tree-data="folderTree" style="height: 220px" />
    </div>

    <div class="xs-section">
      <div class="xs-label">CodeHighlighter</div>
      <CodeHighlighter lang="ts" header="agent-reply.ts">{{ codeSample }}</CodeHighlighter>
    </div>

    <div class="xs-section">
      <div class="xs-label">Mermaid</div>
      <Mermaid>{{ chart }}</Mermaid>
    </div>

    <div class="xs-section xs-inline">
      <Button size="small" @click="notify">
        <template #icon><IconNotification /></template>
        {{ $t('qa.ai.showcase.notification') }}
      </Button>
      <span class="xs-hint">{{ notifyHint }}</span>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'XComponentsShowcaseCard' };
</script>

<script setup lang="ts">
import { ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { App, Button } from 'antdv-next';
import { CodeHighlighter, FileCard, Folder, Mermaid, notification as xNotification } from 'ant-design-x-vue';
import { IconNotification } from '@/ui/icons';

defineProps<{ data?: any }>();

const { t } = useI18n();
const { message } = App.useApp();

const files = [
  { key: 'spec', name: '需求文档-登录.md', byte: 20480, description: '2026-12-10 更新' },
  { key: 'case', name: '登录测试用例.xlsx', byte: 51200, description: '86 条用例' },
  { key: 'chart', name: '流程说明.pdf', byte: 102400 },
];

const folderTree = [
  {
    title: 'qa-docs',
    path: 'qa-docs',
    children: [
      {
        title: 'requirements',
        path: 'qa-docs/requirements',
        children: [
          { title: 'login.md', path: 'qa-docs/requirements/login.md', content: '# 登录需求\n\n- 支持短信验证码登录\n- 支持企业 SSO' },
        ],
      },
      {
        title: 'cases',
        path: 'qa-docs/cases',
        children: [
          { title: 'login-cases.md', path: 'qa-docs/cases/login-cases.md', content: '# 登录用例\n\n1. 账号密码登录\n2. 验证码登录' },
        ],
      },
    ],
  },
];

const codeSample = `interface AgentReply {
  sessionId: number;
  message: string;
}

async function reply(input: string): Promise<AgentReply> {
  return { sessionId: 1, message: \`已收到：\${input}\` };
}`;

const chart = `flowchart LR
  A[用户提问] --> B{意图识别}
  B -->|需求检索| C[需求库]
  B -->|用例生成| D[用例工作台]
  C --> E[流式回复]
  D --> E`;

const notifyHint = ref('');

async function notify() {
  if (typeof globalThis.Notification === 'undefined') {
    notifyHint.value = t('qa.ai.showcase.notifyUnsupported');
    return;
  }
  notifyHint.value = t('qa.ai.showcase.notifyRequesting');
  const permission = xNotification.permission === 'granted'
    ? 'granted'
    : await xNotification.requestPermission();
  if (permission !== 'granted') {
    notifyHint.value = t('qa.ai.showcase.notifyBlocked');
    message.warning(notifyHint.value);
    return;
  }
  xNotification.open({
    title: t('qa.ai.showcase.notifyTitle'),
    body: t('qa.ai.showcase.notifyBody'),
    tag: 'moka-x-demo',
    duration: 5,
  });
  notifyHint.value = t('qa.ai.showcase.notifySent');
}
</script>

<style scoped>
.x-showcase { display: flex; flex-direction: column; gap: 12px; padding: 12px; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); max-width: 720px; }
.xs-title { font-size: 14px; font-weight: 600; color: var(--ant-color-text); }
.xs-section { display: flex; flex-direction: column; gap: 6px; }
.xs-label { font-size: 12px; color: var(--ant-color-text-tertiary); }
.xs-inline { flex-direction: row; align-items: center; gap: 8px; }
.xs-hint { font-size: 12px; color: var(--ant-color-text-tertiary); }
</style>
