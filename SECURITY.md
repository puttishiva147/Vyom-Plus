# Security Policy

## Supported versions

Security fixes are currently handled on the default branch. No formal release support window or guaranteed response time has been established.

## Reporting a vulnerability

Please do not publish exploitable vulnerabilities, pairing tokens, device addresses, private logs or personal data in a public issue.

Use GitHub's **Report a vulnerability** / private vulnerability reporting feature for this repository when it is enabled. If it is unavailable, contact the maintainer through the private contact route on the [GitHub profile](https://github.com/puttishiva147) and provide a concise description.

Include:
- affected commit or workflow;
- Android version and device details, if relevant;
- reproducible steps and impact;
- a suggested mitigation, if known.

Please allow the maintainer a reasonable opportunity to investigate and prepare a fix before public disclosure.

## Security-sensitive areas

- TV pairing token handling and the `X-Vyom-Key` request header;
- local-network HTTP transport;
- Android accessibility and notification-listener services;
- microphone and notification permissions;
- GitHub Actions workflows and release artifacts.

The current TV connection uses plain HTTP on a private network. Do not treat it as encrypted or safe for untrusted networks.
