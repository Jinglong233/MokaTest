<template>
  <Card v-if="variant === 'banner'" class="welcome-banner" variant="borderless">
    <div class="welcome-banner-body">
      <div class="welcome-banner-text">
        <div class="welcome-banner-eyebrow">Mokatest 项目中心</div>
        <div class="welcome-banner-title">欢迎回来{{ userName ? `，${userName}` : '' }}</div>
        <div class="welcome-banner-desc">今天是 {{ today }}，从这里开始你的质量管理工作流</div>
      </div>
      <div class="welcome-banner-features">
        <div v-for="feature in featureCards" :key="feature.key" class="welcome-banner-feature">
          <div
            class="welcome-banner-icon"
            :style="{ background: feature.iconBg, color: feature.iconColor }"
          >
            <component :is="feature.icon" style="width: 18px; height: 18px;"/>
          </div>
          <div class="welcome-banner-feature-title">{{ feature.title }}</div>
        </div>
      </div>
    </div>
  </Card>
  <div v-else class="empty-state">
    <!-- Hero 分割区域 -->
    <section class="hero-section">
      <div class="hero-content">
        <div class="hero-eyebrow">Mokatest 项目中心</div>
        <h1 class="hero-title">从这里开始你的<br />质量管理工作流</h1>
        <p class="hero-tagline">
          创建项目后，即可统一管理需求、用例、BUG、自动化测试与测试计划，
          让测试工作从分散走向体系化。
        </p>
        <div class="hero-actions">
          <Button
            type="primary"
            shape="round"
            size="large"
            @click="emit('create')"
          >
            <template #icon>
              <AddOutline style="width: 16px; height: 16px;"/>
            </template>
            创建项目
          </Button>
          <Button
            type="text"
            size="large"
            @click="emit('back')"
          >
            <template #icon>
              <ArrowBackOutline style="width: 16px; height: 16px;"/>
            </template>
            {{ backLabel }}
          </Button>
        </div>
      </div>

      <div class="hero-visual">
        <div class="preview-window">
          <div class="preview-header">
            <div class="preview-dots">
              <span></span>
              <span></span>
              <span></span>
            </div>
            <div class="preview-title">项目总览</div>
          </div>
          <div class="preview-body">
            <div class="preview-stats">
              <div class="preview-stat">
                <div class="preview-stat-value">128</div>
                <div class="preview-stat-label">需求</div>
              </div>
              <div class="preview-stat">
                <div class="preview-stat-value">56</div>
                <div class="preview-stat-label">用例</div>
              </div>
              <div class="preview-stat">
                <div class="preview-stat-value">12</div>
                <div class="preview-stat-label">BUG</div>
              </div>
            </div>
            <div class="preview-chart">
              <div class="preview-chart-bar" style="height: 40%;"></div>
              <div class="preview-chart-bar" style="height: 70%;"></div>
              <div class="preview-chart-bar" style="height: 55%;"></div>
              <div class="preview-chart-bar" style="height: 85%;"></div>
              <div class="preview-chart-bar" style="height: 60%;"></div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- Features 区域 -->
    <section class="features-section">
      <div class="features-grid">
        <Card
          v-for="feature in featureCards"
          :key="feature.key"
          class="feature-card"
          variant="borderless"
        >
          <div class="feature-card-body">
            <div
              class="feature-icon"
              :style="{ background: feature.iconBg, color: feature.iconColor }"
            >
              <component :is="feature.icon" style="width: 24px; height: 24px;"/>
            </div>
            <div class="feature-title">{{ feature.title }}</div>
            <ul class="feature-list">
              <li v-for="item in feature.items" :key="item">{{ item }}</li>
            </ul>
          </div>
        </Card>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import {
  AddOutline,
  ArrowBackOutline,
  CalendarOutline,
  CodeSlashOutline,
  DocumentOutline,
  ListOutline,
} from '@vicons/ionicons5';
import { Button, Card } from 'antdv-next';
import dayjs from 'dayjs';

withDefaults(
  defineProps<{
    variant?: 'fullscreen' | 'banner';
    backLabel?: string;
    userName?: string;
  }>(),
  { variant: 'fullscreen', backLabel: '返回工作台' }
);

const emit = defineEmits<{
  (e: 'create'): void;
  (e: 'back'): void;
}>();

const today = dayjs().format('YYYY年M月D日');

const featureCards = [
  {
    key: 'qa',
    title: '质量管理',
    icon: ListOutline,
    iconBg: '#e8f3fd',
    iconColor: '#2080f0',
    items: ['需求管理', '用例管理', 'BUG 跟踪'],
  },
  {
    key: 'auto',
    title: '自动化测试',
    icon: CodeSlashOutline,
    iconBg: '#e8f7ef',
    iconColor: '#18a058',
    items: ['UI 场景', 'API 接口', '定时任务'],
  },
  {
    key: 'plan',
    title: '测试计划',
    icon: CalendarOutline,
    iconBg: '#fdf3e3',
    iconColor: '#f0a020',
    items: ['计划执行', '进度追踪', '用例分配'],
  },
  {
    key: 'report',
    title: '测试报告',
    icon: DocumentOutline,
    iconBg: '#f5e8ff',
    iconColor: '#722ed1',
    items: ['执行统计', '趋势分析', '多维报表'],
  },
];
</script>

<style scoped>
/* 概览页顶部欢迎卡片 */
.welcome-banner {
  margin-bottom: 16px;
  border-radius: 12px;
}
.welcome-banner :deep(.ant-card-body) {
  padding: 16px 20px;
}
.welcome-banner-body {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
}
.welcome-banner-eyebrow {
  display: inline-block;
  font-size: 12px;
  font-weight: 600;
  color: var(--ant-color-primary);
  background: var(--ant-color-primary-bg);
  padding: 2px 10px;
  border-radius: 1rem;
  margin-bottom: 6px;
}
.welcome-banner-title {
  font-size: 18px;
  font-weight: 700;
  color: var(--ant-color-text);
  line-height: 1.4;
}
.welcome-banner-desc {
  font-size: 13px;
  color: var(--ant-color-text-secondary);
  margin-top: 2px;
}
.welcome-banner-features {
  display: flex;
  align-items: center;
  gap: 20px;
  flex-wrap: wrap;
}
.welcome-banner-feature {
  display: flex;
  align-items: center;
  gap: 8px;
}
.welcome-banner-icon {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.welcome-banner-feature-title {
  font-size: 13px;
  font-weight: 500;
  color: var(--ant-color-text-secondary);
}

.empty-state {
  min-height: var(--page-container-height, calc(100vh - 60px));
  padding: 0;
  background-color: var(--ant-color-bg-layout);
  overflow-y: auto;
}

/* Hero 分割布局 */
.hero-section {
  max-width: 1200px;
  margin: 0 auto;
  padding: 4rem 2rem 3rem;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 4rem;
  align-items: center;
}
.hero-content {
  max-width: 520px;
}
.hero-eyebrow {
  display: inline-block;
  font-size: 0.85rem;
  font-weight: 600;
  color: var(--ant-color-primary);
  background: var(--ant-color-primary-bg);
  padding: 0.35rem 0.85rem;
  border-radius: 2rem;
  margin-bottom: 1.25rem;
}
.hero-title {
  font-size: 2.75rem;
  font-weight: 700;
  line-height: 1.2;
  color: var(--ant-color-text);
  margin: 0 0 1.25rem;
  letter-spacing: -0.02em;
}
.hero-tagline {
  font-size: 1.05rem;
  line-height: 1.7;
  color: var(--ant-color-text-tertiary);
  margin: 0 0 2rem;
}
.hero-actions {
  display: flex;
  gap: 1rem;
  flex-wrap: wrap;
}

/* 右侧视觉预览 */
.hero-visual {
  display: flex;
  justify-content: center;
  align-items: center;
}
.preview-window {
  width: 100%;
  max-width: 480px;
  background: var(--ant-color-bg-container);
  border-radius: 1rem;
  box-shadow: 0 20px 50px -12px rgba(0, 0, 0, 0.1);
  border: 1px solid var(--ant-color-border-secondary);
  overflow: hidden;
}
.preview-header {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  padding: 1rem 1.25rem;
  background: var(--ant-color-fill-quaternary);
  border-bottom: 1px solid var(--ant-color-border-secondary);
}
.preview-dots {
  display: flex;
  gap: 0.4rem;
}
.preview-dots span {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--ant-color-border-secondary);
}
.preview-dots span:nth-child(1) { background: #f87171; }
.preview-dots span:nth-child(2) { background: #fbbf24; }
.preview-dots span:nth-child(3) { background: #34d399; }
.preview-title {
  font-size: 0.85rem;
  font-weight: 500;
  color: var(--ant-color-text-secondary);
}
.preview-body {
  padding: 1.5rem;
}
.preview-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 1rem;
  margin-bottom: 1.5rem;
}
.preview-stat {
  text-align: center;
  padding: 1rem;
  background: var(--ant-color-fill-quaternary);
  border-radius: 0.75rem;
}
.preview-stat-value {
  font-size: 1.5rem;
  font-weight: 700;
  color: var(--ant-color-text);
}
.preview-stat-label {
  font-size: 0.75rem;
  color: var(--ant-color-text-tertiary);
  margin-top: 0.25rem;
}
.preview-chart {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 0.75rem;
  height: 120px;
  padding: 1rem;
  background: var(--ant-color-fill-quaternary);
  border-radius: 0.75rem;
}
.preview-chart-bar {
  flex: 1;
  background: linear-gradient(180deg, #18a058 0%, #36ad6a 100%);
  border-radius: 0.25rem 0.25rem 0 0;
  opacity: 0.8;
}

/* Features 区域 */
.features-section {
  max-width: 1200px;
  margin: 0 auto;
  padding: 2rem 2rem 4rem;
  border-top: 1px solid var(--ant-color-border-secondary);
}
.features-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 1rem;
}
.feature-card {
  border-radius: 1rem;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.05);
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  transition: box-shadow 0.2s ease, transform 0.2s ease;
}
.feature-card:hover {
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
  transform: translateY(-2px);
}
.feature-card :deep(.ant-card-body) {
  padding: 1.25rem;
}
.feature-card-body {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.feature-icon {
  width: 44px;
  height: 44px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 0.75rem;
}
.feature-title {
  font-size: 1rem;
  font-weight: 600;
  color: var(--ant-color-text);
}
.feature-list {
  margin: 0;
  padding-left: 1rem;
  font-size: 0.8rem;
  color: var(--ant-color-text-tertiary);
  line-height: 1.8;
}

/* 响应式 */
@media (max-width: 991px) {
  .hero-section {
    grid-template-columns: 1fr;
    gap: 2.5rem;
    padding: 2.5rem 1.5rem 2rem;
    text-align: center;
  }
  .hero-content {
    max-width: 600px;
    margin: 0 auto;
  }
  .hero-title {
    font-size: 2.25rem;
  }
  .hero-actions {
    justify-content: center;
  }
  .features-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
@media (max-width: 576px) {
  .empty-state {
    padding: 0;
  }
  .hero-section {
    padding: 2rem 1rem 1.5rem;
  }
  .hero-title {
    font-size: 1.75rem;
  }
  .features-section {
    padding: 1.5rem 1rem 2rem;
  }
  .features-grid {
    grid-template-columns: 1fr;
  }
  .preview-stats {
    grid-template-columns: 1fr;
  }
}
</style>
