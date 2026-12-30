# Referral Karma: plan

Status: not built. Waiting for a yes on the rules below.

## What it does
A developer shares `buildgatehub.com/dev/<handle>?invite=1`. When someone new joins from that link and becomes a real tester, both get +75 Karma.

## Rules
1. **Pays after 3 check-ins on 3 different days**, on apps that belong to neither of the two people.
   Publishing an app does not pay by itself. A listing takes minutes to fake, and Karma moves apps up Discover.
2. **New accounts only.** The invite is attached once, within 24 hours of signing up, and cannot be changed.
3. **You cannot invite yourself or the person who invited you.**
4. **At most 10 paid invites per person.** This caps what a farm of fake accounts can earn at 750 Karma.
5. Both sides see it in their Karma history as "Invite bonus".

## How the invite survives sign-up
- **Web:** the handle is saved in the browser when the link opens, then sent once after the first sign-in.
- **Android:** a link opened in the app works the same way. Someone who installs from Google Play first loses the link, so the sign-up screen also needs an optional "Who invited you?" field.

## What has to change
- **Database:** a `referrals` table (new person, inviter, date, date paid) that only the server can write; a function to attach an invite; a step after each check-in that pays when rule 1 is met; a new Karma history reason.
- **App and web:** keep the handle through sign-up, the optional field, and an "Invite a developer" button on your own profile.
- **Tests:** paid once only, same-day check-ins do not count, own apps do not count, old accounts and self-invites refused, the cap holds.

## Decide before building
- Is +75 right? A daily check-in pays 10, so this equals about a week of testing, for each person.
- Is a cap of 10 right?
