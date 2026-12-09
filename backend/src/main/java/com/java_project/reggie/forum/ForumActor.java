package com.java_project.reggie.forum;

import com.java_project.reggie.common.BaseContext;
import lombok.Value;

import static com.java_project.reggie.forum.ForumException.forbidden;

@Value
class ForumActor {
    long id;
    String kind;
    String role;

    static ForumActor current() {
        Long id = BaseContext.getThreadLocal();
        if (id == null) {
            throw ForumException.unauthorized();
        }
        String kind = BaseContext.getType();
        String role = BaseContext.getRole();
        if ("user".equals(kind) && "student".equals(role)) {
            return new ForumActor(id, kind, role);
        }
        if ("employee".equals(kind) && ("merchant".equals(role) || "admin".equals(role))) {
            return new ForumActor(id, kind, role);
        }
        throw forbidden("此账号没有论坛访问权限");
    }

    static ForumActor moderator() {
        ForumActor actor = current();
        if (!actor.isAdmin()) {
            throw forbidden("需要论坛管理权限");
        }
        return actor;
    }

    boolean isAdmin() {
        return "admin".equals(role);
    }

    void requireParticipant() {
        if (isAdmin()) {
            throw forbidden("请使用学生或商家账号参与讨论");
        }
    }

    boolean owns(String actorKind, long actorId) {
        return id == actorId && kind.equals(actorKind);
    }
}
