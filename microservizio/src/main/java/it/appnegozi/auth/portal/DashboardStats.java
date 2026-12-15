package it.appnegozi.auth.portal;

/** I numeri mostrati nel cruscotto. */
public record DashboardStats(long activeTenants, long suspendedTenants, long users, long disabledUsers) {
}
