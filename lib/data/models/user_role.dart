/// Ruolo dell'utente all'interno di un negozio.
enum UserRole {
  owner, // titolare
  staff, // commesso
  customer; // cliente

  /// Titolare e commessi accedono all'area commerciante.
  bool get isMerchant => this == owner || this == staff;
}
