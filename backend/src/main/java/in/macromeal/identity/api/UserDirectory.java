package in.macromeal.identity.api;

/** What other modules may ask about a user. */
public interface UserDirectory {

    UserView get(long userId);

    record UserView(long id, String phone, String name, Role role) {}
}
