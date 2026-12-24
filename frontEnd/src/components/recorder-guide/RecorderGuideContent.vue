<template>
  <div v-if="horizontal" class="recorder-guide-horizontal">
    <div class="rg-h-info">
      <div class="rg-h-title-row">
        <icon-video-camera class="rg-h-title-icon"/>
        <span class="rg-h-title">{{ $t('components.recorderGuide.title') }}</span>
      </div>
      <div class="rg-h-tip">{{ $t('components.recorderGuide.tip') }}</div>
      <div class="rg-h-steps">
        <div class="rg-step">
          <span class="rg-step-num">1</span>
          <span class="rg-step-text">{{ $t('components.recorderGuide.step1', { name: OFFICIAL_ACCOUNT_NAME }) }}</span>
        </div>
        <div class="rg-step">
          <span class="rg-step-num">2</span>
          <span class="rg-step-text">
            {{ $t('components.recorderGuide.step2a') }}
            <span class="keyword">{{ RECORDER_KEYWORD }}</span>
            {{ $t('components.recorderGuide.step2b') }}
          </span>
        </div>
      </div>
    </div>
    <div class="rg-h-qr-wrap">
      <img src="/official-account-qrcode.png" :alt="$t('components.recorderGuide.qrcodeAlt')" class="rg-h-qr"/>
    </div>
  </div>

  <div v-else class="recorder-modal">
    <Alert type="info" :closable="false" :message="$t('components.recorderGuide.tip')" />
    <div class="recorder-steps">
      <div class="step">
        <div class="step-num">1</div>
        <div class="step-text">{{ $t('components.recorderGuide.step1', { name: OFFICIAL_ACCOUNT_NAME }) }}</div>
      </div>
      <div class="qrcode-wrap">
        <img src="/official-account-qrcode.png" :alt="$t('components.recorderGuide.qrcodeAlt')" class="qrcode"/>
      </div>
      <div class="step">
        <div class="step-num">2</div>
        <div class="step-text">
          {{ $t('components.recorderGuide.step2a') }}
          <span class="keyword">{{ RECORDER_KEYWORD }}</span>
          {{ $t('components.recorderGuide.step2b') }}
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts" setup>
import { Alert } from 'antdv-next';

withDefaults(defineProps<{
  horizontal?: boolean;
}>(), {
  horizontal: false,
});

const OFFICIAL_ACCOUNT_NAME = 'MokaTest';
const RECORDER_KEYWORD = 'MokaTest录制插件';
</script>

<style scoped lang="less">
.keyword {
  display: inline-block;
  padding: 0 6px;
  margin: 0 2px;
  border-radius: 4px;
  background: #fff7e8;
  color: #ff7d00;
  font-weight: 600;
}

.recorder-modal {
  display: flex;
  flex-direction: column;
  gap: 16px;

  .recorder-steps {
    display: flex;
    flex-direction: column;
    gap: 12px;

    .step {
      display: flex;
      align-items: flex-start;
      gap: 10px;

      .step-num {
        flex-shrink: 0;
        width: 20px;
        height: 20px;
        border-radius: 50%;
        background: #1677ff;
        color: #fff;
        font-size: 12px;
        display: flex;
        align-items: center;
        justify-content: center;
        margin-top: 1px;
      }

      .step-text {
        font-size: 13px;
        color: #1d2129;
        line-height: 1.6;
      }
    }

    .qrcode-wrap {
      display: flex;
      justify-content: center;

      .qrcode {
        width: 160px;
        height: 160px;
        border: 1px solid #e5e6eb;
        border-radius: 8px;
        object-fit: cover;
      }
    }
  }
}

.recorder-guide-horizontal {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  width: 100%;
  min-width: 0;

  .rg-h-info {
    flex: 1;
    min-width: 0;
  }

  .rg-h-title-row {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-bottom: 4px;
  }

  .rg-h-title-icon {
    font-size: 18px;
    color: var(--ant-color-primary, #1677ff);
  }

  .rg-h-title {
    font-size: 15px;
    font-weight: 600;
    color: var(--ant-color-text, #1d2129);
  }

  .rg-h-tip {
    font-size: 12px;
    color: var(--ant-color-text-secondary, #86909c);
    margin-bottom: 12px;
  }

  .rg-h-steps {
    display: flex;
    flex-wrap: wrap;
    gap: 8px 28px;
  }

  .rg-step {
    display: flex;
    align-items: center;
    gap: 8px;
    min-width: 0;
  }

  .rg-step-num {
    flex-shrink: 0;
    width: 20px;
    height: 20px;
    border-radius: 50%;
    background: var(--ant-color-primary, #1677ff);
    color: #fff;
    font-size: 12px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
  }

  .rg-step-text {
    font-size: 13px;
    line-height: 1.6;
    color: var(--ant-color-text, #1d2129);
  }

  .rg-h-qr-wrap {
    flex-shrink: 0;
    display: flex;
    align-items: center;
    justify-content: center;

    .rg-h-qr {
      width: 124px;
      height: 124px;
      border: 1px solid var(--ant-color-border-secondary, #e5e6eb);
      border-radius: 8px;
      object-fit: cover;
      background: #fff;
    }
  }
}

@media (max-width: 768px) {
  .recorder-guide-horizontal {
    gap: 16px;

    .rg-h-qr-wrap .rg-h-qr {
      width: 96px;
      height: 96px;
    }
  }
}
</style>
