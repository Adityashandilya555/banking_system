# Overdrafts

Source: CoreBank product rules (backend TransactionService, database constraint chk_balance_non_negative)

## No overdrafts
CoreBank does not allow overdrafts. A withdrawal or transfer that would take an account below zero rupees is refused
before it happens, and the balance stays as it was. The limit is checked by the app and again by the database,
so a balance can never go negative.

## When funds are short
To send more than an account holds, first move money in from another of your accounts or pay cash in at a branch
(bank staff credit it to the account), then try again. The most you can withdraw or send is the account's full balance shown on the Accounts page.
