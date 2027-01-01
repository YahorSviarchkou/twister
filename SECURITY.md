# Security

Please do not describe a vulnerability in a public issue, discussion or pull request.

Report it privately: open the [Security tab](https://github.com/YahorSviarchkou/twister/security) of this repository and choose **Report a vulnerability**. Only the maintainer sees the report.

Say what you did, what happened and which version you used, shown under "About" in Settings. Please leave out real customer data, database files and logs with names or phones.

Twister is maintained by one person in their free time. Fixes go into the newest version only.

Some limits are known and described in the [decision on sign-in](tw-docs/adr/0010-users-roles-and-pin-sign-in.md): the database is not encrypted, and the PIN does not protect it from someone who can read the files of the computer.
