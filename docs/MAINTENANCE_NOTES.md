# Maintenance and sustainability

- Technical: Bridge interfaces permit different payment providers without duplicating
  each service class. This benefit comes with the additional abstraction and
  integration test burden. The aggregate and immutable estimates restrict accidental state
  changes; the single in-memory manager is unsuitable for persistent multi-site use.
- Individual: predictable messages and automated tests assist developers and clinicians;
  the console demo is not usable as a clinical interface. A future interface should be
  accessible, expose clear consent and review states, and avoid cognitive overload.
- Social: fail-closed history checks and data minimization improve accountability; IDs
  simulate identity and do not constitute production access control.
- Economic: reusable components can reduce maintenance effort and precise itemization can
  reduce billing errors; real insurer integration and schema migration add costs.
- Environmental: in-memory tests and small synthetic fixtures avoid unnecessary services.
  No actual energy measurement was performed. A realistic deployment should measure
  latency, resource consumption and storage/replication before claiming environmental gains.
- Reverse engineering: public interfaces and versioned audit records clarify behavior.
  Recovering undocumented intent from code alone is limited; the ASE1 UML and stakeholder review are also needed.
