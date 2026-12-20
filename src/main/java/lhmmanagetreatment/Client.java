package lhmmanagetreatment;

public record Client(String clientId, String fullName, String contact) {
    public Client {
        clientId = Money.required(clientId, "Client ID");
        fullName = Money.required(fullName, "Name");
        contact = Money.required(contact, "Contact");
    }
}
