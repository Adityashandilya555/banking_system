# Transfers

Source: CoreBank product rules (backend TransactionService, docs/ARCHITECTURE.md)

## Sending money
A transfer sends money from one of your accounts to any CoreBank account number, your own or another customer's.
Transfers are instant: the money leaves one account and arrives in the other at once. Only CoreBank account
numbers can receive transfers. You cannot send money to another bank, a UPI ID or a card.

## What a transfer needs
The sending account must be active and hold at least the amount being sent. The receiving account must exist and
be active. The amount must be more than zero with at most two decimal places, and an account cannot transfer to
itself. Both sides of a transfer share one reference starting TRF.

## When a transfer fails
A transfer is all or nothing. If any check fails, for example insufficient funds, a frozen account or an unknown
account number, neither account changes and the reason is shown. Nothing is lost in between.
