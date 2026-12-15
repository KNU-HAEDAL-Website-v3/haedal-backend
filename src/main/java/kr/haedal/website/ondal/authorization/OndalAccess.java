package kr.haedal.website.ondal.authorization;

import kr.haedal.website.user.entity.ServiceId;
import kr.haedal.website.user.entity.User;

public final class OndalAccess {
    private OndalAccess() {}

    public static boolean canOperate(User user) {
        return user.canManageMembers() || user.canOperate(ServiceId.ONDAL);
    }
}
