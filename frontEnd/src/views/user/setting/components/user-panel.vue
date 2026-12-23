<template>
  <Card variant="borderless" class="user-panel-card">
    <div class="panel-row">
      <Upload
          :custom-request="customRequest"
          :show-upload-list="false"
          accept="image/*"
      >
        <div class="avatar-trigger">
          <Avatar :size="100" shape="circle" :src="avatarUrl || undefined" class="info-avatar">
            {{ (userStore.userInfo.username || 'U').slice(0, 1) }}
          </Avatar>
          <div class="avatar-upload-hint">点击上传，图片不超过 1MB</div>
        </div>
      </Upload>
      <div class="info-grid">
        <div v-for="item in renderData" :key="item.label" class="info-item">
          <span class="info-label">{{ item.label }}</span>
          <span class="info-value" :title="item.value || ''">{{ item.value || '-' }}</span>
        </div>
      </div>
    </div>
  </Card>
</template>

<script lang="ts" setup>
import {computed} from 'vue';
import {App, Avatar, Card, Upload} from 'antdv-next';
import type {UploadProps} from 'antdv-next';
import {useUserStore} from '@/store';
import {uploadAvatar} from '@/api/MyApi/user';

const { message } = App.useApp();
const userStore = useUserStore();

const renderData = computed<any[]>(() => [
  {
    label: '用户名',
    value: userStore.userInfo.username,
  },
  {
    label: '昵称',
    value: userStore.userInfo.nickname,
  },
  {
    label: '邮箱',
    value: userStore.userInfo.email,
  },
  {
    label: '手机号码',
    value: userStore.userInfo.phone,
  },
]);

const avatarUrl = computed(() => userStore.userInfo.avatar);

const customRequest: NonNullable<UploadProps['customRequest']> = ({ file, onError, onSuccess }) => {
  const avatarFile = file as File;
  (async () => {
    try {
      // 头像文件大小校验：最大 1MB
      if (avatarFile.size > 1 * 1024 * 1024) {
        message.error('头像文件大小不能超过 1MB');
        onError?.(new Error('头像文件大小不能超过 1MB'));
        return;
      }
      // 头像文件格式校验：仅允许图片
      if (!avatarFile.type.startsWith('image/')) {
        message.error('头像仅支持图片格式（jpg、png、gif 等）');
        onError?.(new Error('头像仅支持图片格式'));
        return;
      }
      const res: any = await uploadAvatar(avatarFile);
      // 更新 store 中的头像（面板随 computed 自动刷新）
      userStore.setInfo({ avatar: res.data });
      message.success('头像更新成功');
      onSuccess?.(res.data);
    } catch (error) {
      message.error('头像上传失败');
      onError?.(error as Error);
    }
  })();
};
</script>

<style scoped lang="less">
.user-panel-card :deep(.ant-card-body) {
  padding: 14px 0 4px 4px;
}

.panel-row {
  display: flex;
  align-items: center;
  gap: 48px;
  padding: 4px 0;
}

.avatar-trigger {
  display: flex;
  flex-direction: column;
  align-items: center;
  cursor: pointer;
}

.info-avatar {
  background: var(--color-fill-2);
  font-size: 36px;
}

.avatar-upload-hint {
  text-align: center;
  font-size: 12px;
  color: var(--color-text-3);
  margin-top: 8px;
}

.info-grid {
  flex: 1;
  min-width: 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px 48px;
}

.info-item {
  display: flex;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
}

.info-label {
  flex-shrink: 0;
  width: 60px;
  font-size: 13px;
  color: #86909c;
}

.info-value {
  flex: 1;
  min-width: 0;
  font-size: 14px;
  font-weight: 500;
  color: #1d2129;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
