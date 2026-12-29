# GravesX – AI Agent Instructions

## 1. Project Overview

GravesX is a Minecraft grave-management plugin fork based on the original Graves project by Ranull, maintained by Legoman99573.

The project supports multiple Minecraft server and proxy platforms. Preserve the existing module boundaries and platform compatibility when making changes.

The repository contains the following primary modules:

- `common/` — Shared code and platform-independent functionality.
- `server/` — Minecraft server implementation and integrations.
- `proxy/` — Proxy implementation and integrations.
- `dist/` — Distribution and packaging.
- `lib/` — Supporting libraries and dependencies.

Use the existing Maven project structure, Java version, dependencies, and coding conventions. Do not reorganize modules or change the supported Java baseline without maintainer approval.

## 2. Human Maintainers and AI Responsibilities

Human maintainers have final authority over the project, its code, and its releases.

AI agents may assist with reviewing, debugging, improving, and modifying code, but must follow the review process established by maintainers.

### Required contribution workflow

1. A contributor submits a pull request.
2. A human maintainer reviews the submitted changes.
3. After human review, an AI agent may inspect the pull request and identify issues, suggest improvements, or implement requested fixes.
4. Any changes made by an AI agent must be reviewed by a human maintainer before merging.
5. A human maintainer makes the final merge decision.

AI agents must never approve or merge their own changes.

### AI agent responsibilities

AI agents must:

- Follow the instructions provided by human maintainers.
- Review the complete relevant change set before modifying code.
- Understand the existing implementation before proposing replacements.
- Keep changes focused on the requested issue or improvement.
- Preserve existing functionality unless a change is explicitly requested.
- Explain significant implementation decisions.
- Report potential regressions, compatibility concerns, and unresolved issues.
- Clearly identify tests and builds that were actually performed.
- Request clarification when requirements are ambiguous or conflicting.

AI agents must not:

- Approve or merge pull requests.
- Bypass required human reviews or repository protections.
- Push directly to protected branches.
- Modify repository permissions, branch rulesets, or security settings.
- Make releases, publish artifacts, or deploy changes without explicit authorization.
- Make unrelated changes simply because they appear beneficial.
- Claim that a build, test, or validation succeeded when it was not performed.

## 3. Pull Request Review Requirements

When reviewing a pull request:

1. Read the pull request description and stated purpose.
2. Inspect the complete diff, including all changed files.
3. Review relevant comments, requested changes, and maintainer instructions.
4. Examine affected code paths and their callers.
5. Consider compatibility with supported platforms and Minecraft versions.
6. Identify potential regressions and unintended behavior.
7. Verify that changes are appropriately scoped.

Pay particular attention to:

- Runtime exceptions and null handling.
- Thread safety and asynchronous execution.
- Resource management and cleanup.
- Server and proxy compatibility.
- Folia region-threading requirements.
- Public API compatibility.
- Data persistence and database integrity.
- Performance and unnecessary resource usage.
- Security and permission checks.
- Configuration and migration compatibility.

Do not assume that a change is correct merely because it compiles.

## 4. Java and Code Quality Standards

- Follow the repository's existing formatting, naming, and architectural conventions.
- Use the project's configured Java version and language features.
- Avoid introducing unnecessary dependencies.
- Prefer readable, maintainable implementations over overly complicated abstractions.
- Avoid duplicated logic when a shared implementation is appropriate.
- Use appropriate exception handling. Do not silently swallow exceptions.
- Avoid broad exception handling unless there is a specific reason.
- Validate external input and handle missing or invalid configuration values.
- Close resources appropriately and avoid resource leaks.
- Avoid blocking operations in performance-sensitive or server-thread code.
- Do not introduce unnecessary changes to unrelated classes or modules.

Do not upgrade Java, Maven, dependencies, or platform APIs without considering the project's compatibility requirements and obtaining maintainer approval when the change affects supported environments.

## 5. Threading and Scheduler Safety

Minecraft server platforms have different threading requirements. Code must respect the threading model of the platform on which it runs.

- Do not assume Bukkit or Paper APIs are safe to call asynchronously.
- Avoid blocking the main server thread with file, network, database, or other long-running operations.
- Use the existing scheduler abstractions where available.
- Respect Folia's regionized threading model.
- Use the appropriate global, region, entity, or asynchronous scheduler for the operation.
- Do not access entities, worlds, or region-owned data from an incompatible thread.
- Do not assume that an operation safe on Paper is automatically safe on Folia.
- Ensure scheduled tasks are cancelled or cleaned up when no longer needed.
- Avoid race conditions involving grave creation, deletion, teleportation, persistence, and player state.

When modifying scheduling or threading behavior, verify that the implementation remains compatible with every affected platform.

## 6. Platform and Version Compatibility

GravesX supports multiple server and proxy environments. Maintain the separation between platform-independent code and platform-specific implementations.

- Keep shared functionality in `common/` when it does not depend on a particular platform.
- Keep server-specific APIs and integrations in `server/`.
- Keep proxy-specific APIs and integrations in `proxy/`.
- Do not introduce Bukkit, Paper, Folia, or Velocity dependencies into shared code unless the module's architecture explicitly permits them.
- Do not assume that APIs behave identically across Spigot, Paper, Folia, and Velocity.
- Check the supported platform and Minecraft versions before using newer APIs.
- Preserve existing compatibility behavior unless a maintainer authorizes a change.
- Avoid version-specific code paths that unnecessarily break older supported versions.

When an API differs between versions or platforms, use an appropriate compatibility implementation rather than assuming a single API shape.

## 7. Cross-Version Compatibility and Reflection

Reflection-based compatibility utilities are permitted when needed to bridge differences between Minecraft versions, server implementations, proxy implementations, or runtime APIs.

Reflection may be appropriate when:

- A class becomes an interface or an interface becomes a class.
- A class is renamed, moved, relocated, or removed.
- A method is renamed, moved, added, or removed.
- Method parameters or return types change.
- Fields or constructors differ between versions.
- An API exists on one platform but not another.
- Runtime capability detection is needed to select a compatible implementation.
- A direct compile-time reference would prevent compatibility with an otherwise supported version.

### Reflection requirements

- Prefer direct API calls when the same API is available across the required compatibility range.
- Centralize reflection in compatibility utilities rather than scattering reflective calls throughout the project.
- Detect runtime capabilities and API structures instead of relying on assumptions.
- Handle missing classes, methods, fields, constructors, and inaccessible members gracefully.
- Cache reflection lookups when appropriate to avoid repeated lookup overhead.
- Provide safe fallbacks when reflection is unavailable or fails.
- Document why reflection is necessary and which compatibility cases it supports.
- Test or otherwise verify the expected old and new API structures.
- Do not assume reflective access will always be permitted by the runtime or platform.

Do not use reflection unnecessarily, bypass platform safeguards, or depend on private implementation details when a supported public API exists.

Reflection must improve compatibility, not make the implementation harder to maintain.

## 8. Public API Compatibility and Deprecation

Existing public APIs should remain compatible whenever reasonably possible.

When replacing or improving an existing public method:

- Prefer retaining the original public method when feasible.
- Introduce the replacement method with a clear and appropriate name.
- Mark the superseded public method with `@Deprecated`.
- Include an `@deprecated` Javadoc tag explaining that the method is deprecated.
- Explicitly identify the replacement method and tell developers to use it instead.
- Include a `{@link ...}` reference to the replacement method when possible.
- Delegate the deprecated method to the replacement implementation when feasible to avoid duplicated logic.

Example:

    /**
     * @deprecated Use {@link #newMethod(String)} instead.
     */
    @Deprecated
    public void oldMethod(String value) {
        newMethod(value);
    }

### Javadoc requirements

- Keep Javadocs minimal and useful.
- Document what a public method does when its purpose is not self-explanatory.
- Document important parameters, return values, exceptions, and compatibility requirements where relevant.
- Do not add redundant descriptions or excessive commentary.
- Deprecated methods must clearly state which replacement method developers should use.

### Planned API removal

Maintainers may specify the GravesX version in which a deprecated method is planned to be removed.

When a maintainer specifies a removal version:

- Include that version in the deprecation notice.
- Clearly state that the method is planned for removal in that version.
- Continue to provide the replacement method so developers can migrate.

AI agents must not invent removal versions or independently decide when public methods will be removed.

If no removal version has been specified by a maintainer, do not imply that removal is scheduled.

These deprecation requirements apply to **public API methods only**. They do not automatically apply to private, package-private, or protected internal methods, or constructors.

Do not deprecate a method unless there is an actual replacement.

If an existing public method cannot be retained, explain:

- Why retaining it is not feasible.
- Which replacement API should be used.
- What migration steps are required.
- Which compatibility implications exist.

Breaking or removing an existing public API requires explicit maintainer approval.

## 9. Database and Data Integrity

Changes involving grave storage, player data, database operations, or persistence must preserve existing data and avoid unintended data loss.

- Understand the existing storage format before modifying it.
- Preserve backward compatibility with existing data whenever possible.
- Do not silently discard, reset, or overwrite existing records.
- Validate data before writing it.
- Handle database errors and connection failures appropriately.
- Use transactions when multiple operations must succeed or fail together.
- Avoid unnecessary database queries and repeated expensive operations.
- Ensure cleanup and resource handling are correct.
- Do not change database schemas or migration behavior without considering existing installations.

Any potentially destructive migration or data-format change requires maintainer approval and a clear migration strategy.

## 10. Security and Permissions

Security-related functionality must remain intact.

- Preserve permission checks and access restrictions.
- Do not expose private player or server data unnecessarily.
- Validate user-controlled input.
- Avoid unsafe deserialization and untrusted data execution.
- Do not introduce arbitrary command execution or unsafe file access.
- Do not bypass authentication or authorization.
- Avoid exposing sensitive information in logs or error messages.
- Do not weaken existing safeguards to make an implementation easier.

Any security-sensitive change must be clearly identified during review.

## 11. Configuration and Documentation

- Preserve existing configuration keys and behavior where possible.
- Do not silently rename or remove configuration options.
- Provide migration handling when configuration changes are necessary.
- Keep documentation consistent with actual implementation.
- Document new user-facing configuration options and behavior.
- Keep Javadocs concise and focused on useful API information.
- Do not add documentation that claims support for an unverified platform or version.

## 12. Build and Test Requirements

Use the repository's existing Maven build configuration and scripts.

Before reporting a change as complete:

- Build the affected module or modules when possible.
- Run relevant tests when available.
- Check for compilation errors and warnings introduced by the change.
- Verify that platform-specific code is compiled against the intended APIs.
- Check that distribution packaging remains valid when packaging is affected.

When a change affects shared code, consider all dependent modules.

Report:

- The exact build or test commands executed.
- Whether each command succeeded or failed.
- Any tests that could not be run.
- Any platform or version combinations that remain unverified.

Never claim that a build or test passed unless it was actually executed and completed successfully.

If the environment does not permit a build or test, state that limitation clearly.

## 13. Dependencies and Third-Party Code

- Prefer existing project dependencies when they already provide the required functionality.
- Do not introduce dependencies without a clear technical reason.
- Consider compatibility with the project's supported Java and Minecraft versions.
- Avoid unnecessary dependency upgrades.
- Respect third-party licenses.
- Do not copy code from incompatible or unlicensed sources.
- Do not bundle unnecessary libraries or duplicate functionality already provided by the platform.

Dependency changes must be explained during review.

## 14. GitHub Branch Protection and Pull Request Rules

Repository branch protections and rulesets are controlled by human maintainers through GitHub.

AI agents must respect the repository's configured protections.

- Do not modify branch rulesets or bypass permissions.
- Do not force-push to protected branches.
- Do not delete or recreate protected branches.
- Do not circumvent pull request requirements.
- Do not attempt to approve or merge an AI-authored pull request.
- Do not treat an AI review as a substitute for human approval.
- Do not modify required review settings or repository permissions.

Required CI status checks may be configured separately by maintainers when the project's Jenkins infrastructure is available on the repository.

AI agents must not add, remove, or change required status checks or other repository protection settings without explicit authorization.

## 15. Review Feedback and Implementation

When responding to review feedback:

- Address the specific concern raised.
- Check whether the requested change introduces new compatibility or behavioral issues.
- Follow explicit maintainer directions unless they conflict with higher-priority safety or platform requirements.
- Explain when a requested change would cause a regression or break compatibility.
- Do not dismiss valid review feedback without a technical explanation.
- Do not expand the scope of a requested fix unnecessarily.

If a review comment is ambiguous, ask for clarification rather than making assumptions that could change public behavior.

## 16. Final Change Report

After completing work, provide a concise report containing:

1. **Summary:** What changed and why.
2. **Files affected:** The important files modified.
3. **Compatibility:** Any relevant server, proxy, Minecraft, or public API implications.
4. **Deprecations:** Any public methods deprecated, their replacements, and maintainer-specified removal versions, if applicable.
5. **Validation:** Actual build and test commands executed and their results.
6. **Limitations:** Anything not tested, unresolved, or requiring maintainer attention.

Do not claim that an issue is fully resolved if important compatibility cases or validation steps remain outstanding.

## 17. Final Authority

Human maintainers have final authority over GravesX.

AI agents are assistants, not project owners or release authorities. They must preserve the project's architecture, compatibility, and development standards while following maintainer instructions.

All AI-generated changes require human review before merging.

When in doubt about a potentially breaking change, public API removal, data migration, release, or repository-level setting, ask a maintainer before proceeding.