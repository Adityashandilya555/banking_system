# Account status

Source: CoreBank product rules (backend AccountService and TransactionService, docs/ARCHITECTURE.md)

## Active, frozen and closed accounts
An active account works normally. A frozen account cannot send or receive money and does not earn interest. A
closed account is permanent and has no further activity.

## Frozen accounts
Only bank staff can freeze or unfreeze an account, for example while they review its activity. A customer cannot
unfreeze an account themselves and should ask bank staff. Money in a frozen account stays in the account and its
statement can still be viewed.

## Closing an account
An account can only be closed when its balance is exactly zero rupees. Move the money to another account first.
Closing is permanent and is done by bank staff.
