<template>
  <LoadError v-if="loadError" @retry="fetchMessages"/>
  <template v-else>
    <Spin :spinning="loading" style="width: 100%">
      <div class="message-list">
        <div
            v-for="item in messageList"
            :key="item.id"
            class="message-item"
            @click="goMessageCenter"
        >
          <Badge :dot="!item.isRead">
            <Avatar shape="circle" class="message-avatar">
              <NotificationsOutline class="message-icon"/>
            </Avatar>
          </Badge>
          <div class="message-main">
            <div class="message-title">{{ item.title }}</div>
            <div class="message-desc">{{ item.content }}</div>
          </div>
          <span class="message-time">{{ item.createTime }}</span>
        </div>
        <Empty v-if="!loading && messageList.length === 0" description="暂无消息"/>
      </div>
    </Spin>
    <div class="footer-link">
      <Button type="link" @click="goMessageCenter">查看全部</Button>
    </div>
  </template>
</template>

<script lang="ts" setup>
import {onMounted, ref} from 'vue';
import {useRouter} from 'vue-router';
import {Avatar, Badge, Button, Empty, Spin} from 'antdv-next';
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
.message-list {
  width: 100%;
}

.message-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px 12px 0;
  cursor: pointer;
  border-radius: 8px;

  & + .message-item {
    border-top: 1px solid var(--color-border-2);
  }

  &:hover,
  &:focus-within {
    background: var(--color-fill-2);
  }
}

.message-avatar {
  flex: 0 0 auto;
  background: rgb(var(--primary-6));
}

.message-icon {
  width: 18px;
  height: 18px;
}

.message-main {
  flex: 1;
  min-width: 0;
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

.message-time {
  flex: 0 0 auto;
  font-size: 12px;
  color: var(--color-text-3);
}

.footer-link {
  display: flex;
  justify-content: flex-end;
  padding: 8px 16px 8px 0;
}
</style>
