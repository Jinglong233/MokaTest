<template>
  <LoadError v-if="loadError" @retry="fetchMessages"/>
  <template v-else>
    <n-spin :show="loading" style="width: 100%">
      <n-list :bordered="false" hoverable>
        <n-list-item
            v-for="item in messageList"
            :key="item.id"
            class="message-item"
            @click="goMessageCenter"
        >
          <template #prefix>
            <n-badge :dot="!item.isRead">
              <n-avatar round :style="{ backgroundColor: 'rgb(var(--primary-6))' }">
                <n-icon :component="NotificationsOutline"/>
              </n-avatar>
            </n-badge>
          </template>
          <div class="message-title">{{ item.title }}</div>
          <div class="message-desc">{{ item.content }}</div>
          <template #suffix>
            <span class="message-time">{{ item.createTime }}</span>
          </template>
        </n-list-item>
        <template #empty>
          <n-empty description="暂无消息"/>
        </template>
      </n-list>
    </n-spin>
    <div class="footer-link">
      <n-button text type="primary" @click="goMessageCenter">查看全部</n-button>
    </div>
  </template>
</template>

<script lang="ts" setup>
import {onMounted, ref} from 'vue';
import {useRouter} from 'vue-router';
import {queryMessageList} from '@/api/message';
import useLoadState from '@/hooks/useLoadState';
import LoadError from '@/components/load-error/index.vue';
import {NotificationsOutline} from '@vicons/ionicons5';

const router = useRouter();
const {loading, loadError, track} = useLoadState();
const messageList = ref<any[]>([]);

const fetchMessages = async () => {
  const res: any = await track(queryMessageList(1, 5));
  messageList.value = res?.data?.records || [];
};

const goMessageCenter = () => {
  router.push({name: 'Message'});
};

onMounted(fetchMessages);
</script>

<style lang="less" scoped>
.message-time {
  font-size: 12px;
  color: var(--color-text-3);
}

.message-item {
  cursor: pointer;
  border-radius: 8px;

  &:hover,
  &:focus-within {
    background: var(--color-fill-2);
  }
}

.message-title {
  font-weight: 500;
  color: var(--color-text-1);
}

.message-desc {
  font-size: 12px;
  color: var(--color-text-3);
  margin-top: 2px;
}

.footer-link {
  display: flex;
  justify-content: flex-end;
  padding: 8px 16px 8px 0;
}
</style>
