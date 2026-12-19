# Security Policy

## Reporting a Vulnerability
Do **not** open public GitHub issues for security vulnerabilities (e.g., cleartext credential leaks, parser crashes, or manifest injection).

Please use **GitHub Private Vulnerability Reporting** (`Security → Advisories → Report a vulnerability`) or contact the repository maintainer privately with:
- Affected version / commit SHA
- Minimal reproduction steps
- Impact assessment

## Security Design Highlights
- HTTPS-only network policy by default (`network_security_config.xml`)
- Declarative JSON-only addon protocol (no dynamic code execution)
- Sensitive preference exclusions in Android backup rules
- Zero analytics SDKs or telemetry beacons
