import axios from "axios";

/**
 * 调试API场景
 * @param sceneId 场景ID
 */
export function debugApiScene(sceneId: number) {
    // 场景最长执行 5 分钟，同步调试需等待全部步骤完成
    return axios.post('/api/apiScene/debug', { sceneId }, { timeout: 300000 })
}
