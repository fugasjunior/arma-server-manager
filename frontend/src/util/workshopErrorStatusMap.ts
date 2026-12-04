import {ErrorStatus} from '../api/generated';

const workshopErrorStatusMap = new Map<ErrorStatus, string>([
    [ErrorStatus.Generic, 'Unidentified error. Please contact the system administrator.'],
    [ErrorStatus.Io, 'File system I/O error. Please contact the system administrator.'],
    [ErrorStatus.NoMatch, 'The mod was not found on the Workshop.'],
    [
        ErrorStatus.NoSubscription,
        "The given Steam account doesn't have correct subscription and cannot download the mod.",
    ],
    [ErrorStatus.Timeout, 'The request timed out, please retry.'],
    [ErrorStatus.WrongAuth, 'Incorrect Steam authorization. Please check your username and password.'],
    [ErrorStatus.ReauthRequired, 'Steam session expired. Re-authenticate on the Settings page.'],
    [
        ErrorStatus.RateLimit,
        'Steam rate limit reached from too many download/install requests. Please wait a while before retrying.',
    ],
    [ErrorStatus.Interrupted, 'The installation was interrupted. Please try again.'],
    [ErrorStatus.NotConsumedByGame, 'This mod is not compatible with any supported game (Arma 3 / DayZ).'],
    [ErrorStatus.ServerNotInstalled, 'The target game server is not installed. Install the server first, then retry.'],
    [
        ErrorStatus.ServerCrashed,
        'The server crashed during its verification run. Check the application log for its output.',
    ],
]);

export default workshopErrorStatusMap;
