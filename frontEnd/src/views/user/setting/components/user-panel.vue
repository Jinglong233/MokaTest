<template>
  <n-card :bordered="false">
    <n-space :size="54">
      <n-upload
          :custom-request="customRequest"
          :show-file-list="false"
          accept="image/*"
      >
        <div class="avatar-trigger">
          <n-avatar :size="100" round class="info-avatar">
            <img v-if="avatarUrl" :src="avatarUrl"/>
            <span v-else>{{ (userStore.userInfo.username || 'U').slice(0, 1) }}</span>
          </n-avatar>
          <div class="avatar-upload-hint">点击上传，图片不超过 1MB</div>
        </div>
      </n-upload>
      <n-descriptions :column="2" label-placement="left" class="panel-descriptions">
        <n-descriptions-item v-for="item in renderData" :key="item.label" :label="`${item.label} :`">
          {{ item.value || '-' }}
        </n-descriptions-item>
      </n-descriptions>
    </n-space>
  </n-card>
</template>

<script lang="ts" setup>
import {computed} from 'vue';
import {useUserStore} from '@/store';
import {Message} from '@/ui/compat/message';
import {uploadAvatar} from '@/api/MyApi/user';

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

const customRequest = ({
  file,
  onError,
  onSuccess,
}: {
  file: { file?: File } | File;
  onError: (e: Error) => void;
  onSuccess: (data?: unknown) => void;
}) => {
  const avatarFile = (file as { file?: File }).file ?? (file as File);
  (async () => {
    try {
      // 头像文件大小校验：最大 1MB
      if (avatarFile.size > 1 * 1024 * 1024) {
        Message.error('头像文件大小不能超过 1MB');
        onError(new Error('头像文件大小不能超过 1MB'));
        return;
      }
      // 头像文件格式校验：仅允许图片
      if (!avatarFile.type.startsWith('image/')) {
        Message.error('头像仅支持图片格式（jpg、png、gif 等）');
        onError(new Error('头像仅支持图片格式'));
        return;
      }
      const res = await uploadAvatar(avatarFile);
      // 更新 store 中的头像（面板随 computed 自动刷新）
      userStore.setInfo({ avatar: res.data });
      Message.success('头像更新成功');
      onSuccess(res.data);
    } catch (error) {
      Message.error('头像上传失败');
      onError(error as Error);
    }
  })();
};
</script>

<style scoped lang="less">
:deep(.n-card-content) {
  padding: 14px 0 4px 4px;
}

.avatar-trigger {
  display: flex;
  flex-direction: column;
  align-items: center;
  cursor: pointer;
}

.info-avatar {
  background: var(--color-fill-2);
}

.avatar-upload-hint {
  text-align: center;
  font-size: 12px;
  color: rgb(var(--gray-6));
  margin-top: 8px;
}

.panel-descriptions {
  :deep(.n-descriptions-table-header) {
    width: 140px;
    font-weight: normal;
    color: rgb(var(--gray-8));
  }

  :deep(.n-descriptions-table-content) {
    padding-left: 8px;
  }
}
</style>
