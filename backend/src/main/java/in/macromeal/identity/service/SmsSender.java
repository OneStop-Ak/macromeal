package in.macromeal.identity.service;

/** Port for the SMS provider. Implement this for whichever provider you sign up with. */
public interface SmsSender {
    void sendOtp(String phone, String code);
}
