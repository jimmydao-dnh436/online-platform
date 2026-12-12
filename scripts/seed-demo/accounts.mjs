// Demo accounts: password handling, the local credentials file and registration through the public API.
import { randomInt } from 'node:crypto';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';

const ALNUM = 'abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789';

/**
 * The backend requires 8-72 ASCII characters with an uppercase letter, a digit and a punctuation mark.
 * The fixed "Aa1!" prefix guarantees all three classes; the random tail provides the entropy.
 */
function generatePassword() {
  const tail = Array.from({ length: 20 }, () => ALNUM[randomInt(ALNUM.length)]).join('');
  return `Aa1!${tail}`;
}

/** Password of the previous run, so a re-run can log in to accounts that already exist. */
function readSavedPassword(file) {
  if (!existsSync(file)) return null;
  const row = readFileSync(file, 'utf8').split('\n').find((l) => l.trim() && !l.startsWith('#'));
  return row?.split('\t')[2]?.trim() || null;
}

/**
 * Order of precedence: SEED_PASSWORD (explicit choice), the saved file (re-run), a fresh random value.
 * The value is never printed; it only goes to the git-ignored local file.
 */
export function resolvePassword(file, env = process.env) {
  return env.SEED_PASSWORD || readSavedPassword(file) || generatePassword();
}

export function writeAccountsFile(file, accounts, password) {
  const rows = accounts.map((a) => `${a.username}\t${a.email}\t${password}`);
  const header = '# Demo accounts (username, email, password; tab separated). Local only, never commit.';
  // 0o600: the file holds a password, so only the current user should be able to read it.
  writeFileSync(file, [header, ...rows, ''].join('\n'), { mode: 0o600 });
}

/**
 * Registers every account that does not exist yet and signs each one in once.
 * Registration is attempted first because a 409 USERNAME_ALREADY_EXISTS is a cheap, explicit "already there".
 * Returns sessions by username plus the number of accounts created now.
 */
export async function ensureAccounts(client, accounts, password, log) {
  const sessions = new Map();
  let created = 0;
  for (const acc of accounts) {
    const { status, data } = await client.publicCall('POST', '/auth/register',
      { username: acc.username, email: acc.email, password, displayName: acc.displayName }, [409]);
    // The backend checks the e-mail before the username, so an existing demo account may answer with either code.
    // The e-mail is derived from the username; if it belongs to someone else the login below fails and says so.
    if (status === 409 && !['USERNAME_ALREADY_EXISTS', 'EMAIL_ALREADY_EXISTS'].includes(data?.code)) {
      throw new Error(`Cannot register ${acc.username}: 409 ${data?.code ?? ''}`);
    }
    if (status !== 409) created++;
    log(`  account ${acc.username}: ${status === 409 ? 'already exists' : 'created'}`);

    const session = client.newSession(acc.username, password);
    try {
      await client.login(session);
    } catch (err) {
      if (err.status === 401) {
        throw new Error(`Login failed for ${acc.username}: wrong password (SEED_PASSWORD or the local file) or the e-mail belongs to another account.`);
      }
      throw err;
    }
    sessions.set(acc.username, session);
  }
  return { sessions, created };
}
