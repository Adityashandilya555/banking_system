# Accounts and interest

Source: CoreBank product rules (backend AccountService and InterestService, docs/ARCHITECTURE.md)

## Account types
CoreBank offers two account types. A savings account earns interest at 4% a year. A current account is for
everyday spending and earns no interest. A customer can hold several accounts of either type. Savings account
numbers start with SB and current account numbers start with CA, followed by 10 digits.

## How savings interest is calculated
Monthly interest on a savings account is the balance multiplied by the annual rate and divided by 12:
balance x 4 / 100 / 12, rounded to the nearest paisa. For example, a balance of 1,00,000 rupees earns 333.33 rupees
in a month. Interest uses the balance at the moment of the monthly run, not the average daily balance, so the
amount changes if the balance changes before then.

## When interest is paid
Interest is paid automatically at 00:05 on the 1st of every month for the month that has just ended. Only active
savings accounts receive interest; frozen, closed and current accounts do not. Each account is credited at most
once per month, so running the interest job again never pays twice. Interest appears on the statement as an
Interest entry with a reference starting INT.
