import type {Router} from 'vue-router';
import {message} from 'antdv-next';
import {useTeamStore, useUserStore} from '@/store';
import {getTeamList} from '@/api/MyApi/team';

// 每次页面会话只需对持久化的 teamId 做一次归属校验，SPA 内后续切换不再重复请求
let teamContextValidated = false;

/**
 * 团队上下文路由守卫
 *
 * 先校验持久化的团队上下文是否属于当前登录用户，避免换号或团队变更后沿用无效 teamId。
 * 访问需要团队上下文的页面时，若当前未选择团队，则自动拉取团队列表并选中第一个。
 * 若用户没有任何团队，则提示并跳转到团队工作台。
 */
export default function setupTeamGuard(router: Router) {
    router.beforeEach(async (to, from, next) => {
        const teamStore = useTeamStore();

        if (to.name === 'login' || to.path.startsWith('/login')) {
            next();
            return;
        }

        let cachedTeamList: any[] | null = null;
        if (!teamContextValidated) {
            const userStore = useUserStore();
            if (userStore.role !== 'super_admin' || !teamStore.hasTeamSelected) {
                try {
                    const res: any = await getTeamList();
                    const teamList = res?.data || [];
                    cachedTeamList = teamList;
                    teamContextValidated = true;

                    const isMember = teamList.some(
                        (t: any) => t.id != null && String(t.id) === String(teamStore.teamId)
                    );
                    if (teamStore.teamId && !isMember) {
                        if (teamList.length > 0 && teamList[0].id != null) {
                            await teamStore.setTeam(String(teamList[0].id), teamList[0].teamName || '个人团队');
                        } else {
                            teamStore.clearTeam();
                        }
                    }
                } catch (e) {
                    // 校验接口失败时不误清当前上下文，留待下次导航重试
                }
            } else {
                teamContextValidated = true;
            }
        }

        // 团队管理、个人中心相关页面不需要自动选团队
        if (to.path.startsWith('/team') || to.path.startsWith('/user')) {
            next();
            return;
        }

        // 已有团队上下文，直接放行
        if (teamStore.hasTeamSelected) {
            next();
            return;
        }

        // 尝试自动选中第一个团队
        try {
            const teamList = cachedTeamList ?? (await getTeamList())?.data ?? [];
            if (teamList.length > 0) {
                const firstTeam = teamList[0];
                if (firstTeam.id != null) {
                    await teamStore.setTeam(String(firstTeam.id), firstTeam.teamName || '个人团队');
                    next();
                    return;
                }
            }
        } catch (e) {
            // 静默处理，后续会提示用户选择或创建团队
        }

        // 无团队可用，引导到团队工作台
        message.warning({
            content: '请先选择或创建一个团队',
            duration: 1500,
        });
        next({name: 'TeamWorkspace'});
    });
}
