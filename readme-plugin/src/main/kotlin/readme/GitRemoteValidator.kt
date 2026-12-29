package readme

/**
 * SAM interface — validates remote git connectivity and permissions.
 * Production: JGitRemoteValidator
 * Test: lambda driven by -Preadme.git.validator.mock system property
 */
public fun interface GitRemoteValidator {
    public fun validate(config: GitConfig): GitValidationResult
}

public sealed class GitValidationResult {
    public object Valid : GitValidationResult()

    public object TokenPlaceholder : GitValidationResult()

    public object Unreachable : GitValidationResult()

    public object RepositoryNotFound : GitValidationResult()

    public object InsufficientPushRights : GitValidationResult()
}
