package com.mokatest.platform.demos.qa.service;

import cn.dev33.satoken.util.SaResult;
import com.baomidou.mybatisplus.extension.repository.IRepository;
import com.mokatest.platform.demos.qa.domain.BugOperationLog;

public interface BugOperationLogService extends IRepository<BugOperationLog> {

    SaResult listByBug(Integer bugId);

    void logOperation(Integer bugId, String fieldName, String oldValue, String newValue, Integer operatorId);
}
