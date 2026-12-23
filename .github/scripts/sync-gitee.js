'use strict';

const { createHash } = require('node:crypto');
const { appendFileSync, mkdtempSync, rmSync } = require('node:fs');
const https = require('node:https');
const { tmpdir } = require('node:os');
const { join } = require('node:path');
const { Readable } = require('node:stream');
const { setTimeout: sleep } = require('node:timers/promises');
const { runGit, tagFromRefs } = require('./sync-atomgit-tag');

const source = 'https://github.com/Monica-Pass/Monica.git';
const target = 'https://gitee.com/takagikuyomi/Monica.git';
const github = 'https://api.github.com/repos/Monica-Pass/Monica/releases';
const gitee = 'https://gitee.com/api/v5/repos/takagikuyomi/Monica/releases';
const preview = 'refs/tags/preview';

function refs(text) {
  const result = new Map();
  for (const line of text.split(/\r?\n/)) {
    const [sha, ref] = line.split('\t');
    if (ref && !ref.endsWith('^{}')) result.set(ref, sha);
  }
  return result;
}

function planPush(upstream, mirror) {
  const current = refs(mirror);
  const changes = [];
  for (const [ref, sha] of refs(upstream)) {
    const previous = current.get(ref);
    if (previous === sha) continue;
    if (previous && ref.startsWith('refs/tags/') && ref !== preview) {
      throw new Error(`Gitee tag conflict: ${ref} (${previous} != ${sha})`);
    }
    changes.push({ ref, sha, previous });
  }
  return changes;
}

async function pushChanges(changes, token, from = source, to = target) {
  // Fetch history only on changes. Use a bare repo so no local or PR refs can leak.
  const cwd = mkdtempSync(join(tmpdir(), 'monica-gitee-'));
  const git = (args, env) => runGit(args, { cwd, env, timeout: 30 * 60 * 1000 });
  try {
    await git(['init', '--bare']);
    const refspecs = changes.map(({ ref }) => `${ref}:${ref}`);
    await git(['fetch', '--no-tags', from, ...refspecs]);
    const fetched = refs(await git(['ls-remote', '--refs', '.']));
    if (changes.some(({ ref, sha }) => fetched.get(ref) !== sha)) {
      throw new Error('GitHub refs changed during fetch. Retry with the current refs.');
    }
    const rolling = changes.find(({ ref }) => ref === preview);
    const lease = rolling?.previous ? [`--force-with-lease=${preview}:${rolling.previous}`] : [];
    // Only the push invokes this helper. No token in argv, Git config or remote URL.
    const helper = 'credential.helper=!f() { if test "$1" = get; then printf "username=takagikuyomi\\npassword=%s\\n" "$GITEE_TOKEN"; fi; }; f';
    await git(['-c', 'credential.helper=', '-c', helper, '-c', 'http.followRedirects=false',
      'push', ...lease, to, ...refspecs], { GITEE_TOKEN: token });
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
}

async function readRefs(url) {
  return runGit(['ls-remote', '--heads', '--tags', url]);
}

async function request(url, { method = 'GET', body, optional = false, binary = false } = {}) {
  const headers = {};
  if (url.startsWith(github) && process.env.GITHUB_TOKEN) {
    headers.Authorization = `Bearer ${process.env.GITHUB_TOKEN}`;
  }
  if (method === 'GET' && url.startsWith(gitee) && process.env.GITEE_TOKEN) {
    headers.Authorization = `token ${process.env.GITEE_TOKEN}`;
  }
  if (binary) headers.Accept = 'application/octet-stream';
  // Retry reads only. After an interrupted write the next run checks Gitee first.
  for (let attempt = 1; ; attempt++) {
    let response;
    try {
      response = await fetch(url, {
        method, headers, body, redirect: binary ? 'follow' : 'error',
        signal: AbortSignal.timeout(binary ? 900000 : 60000),
      });
      if (optional && response.status === 404) return null;
      if (!response.ok) throw new Error(`${method} ${url}: HTTP ${response.status}`);
      return await (binary ? response.blob() : response.json());
    } catch (error) {
      const transient = !response || response.status === 429 || response.status >= 500;
      if (method !== 'GET' || !transient || attempt >= 3) {
        if (!response) throw new Error(`${method} ${url}: ${error.cause?.code || error.name}`);
        throw error;
      }
      await sleep(2000 * attempt);
    }
  }
}

async function listAll(url) {
  const items = [];
  for (let page = 1; ; page++) {
    const batch = await request(`${url}?per_page=100&page=${page}`);
    if (!Array.isArray(batch)) throw new Error(`Invalid list from ${url}`);
    items.push(...batch);
    if (batch.length < 100) return items;
  }
}

async function releasesForRun(event, tag) {
  if (event === 'workflow_dispatch' && tag === '*') {
    const releases = await listAll(github);
    return releases.filter(release => !release.draft).reverse();
  }
  if (event === 'workflow_run') tag = 'preview';
  if (!tag) {
    const latest = await request(`${github}/latest`);
    const rolling = await request(`${github}/tags/preview`, { optional: true });
    return rolling ? [latest, rolling] : [latest];
  }
  const url = `${github}/tags/${encodeURIComponent(tag)}`;
  let release = await request(url);
  if (event !== 'release') return [release];
  // A release can become public while the uploader is still attaching the two ABIs.
  for (let attempt = 0; attempt < 30; attempt++) {
    await sleep(10000);
    const next = await request(url);
    const ready = next.assets.length && next.assets.every(asset => asset.state === 'uploaded');
    if (ready && next.assets.length === release.assets.length) return [next];
    release = next;
  }
  throw new Error(`${tag}: release assets did not settle in five minutes`);
}

function matches(release, metadata) {
  return release?.tag_name === metadata.tag_name && release.name === metadata.name
    && release.prerelease === metadata.prerelease
    && release.body?.replace(/\r\n/g, '\n').trim() === metadata.body;
}

function missingAssets(assets, existing) {
  return assets.filter(asset => {
    const found = existing.find(file => file.name === asset.name);
    if (!found) return true;
    if (found.size !== asset.size) throw new Error(`Gitee attachment size conflict: ${asset.name}`);
    return false;
  });
}

// fetch can time out waiting for headers while a large multipart body is still uploading.
// Use a dedicated socket and keep both an idle timeout and a wall-clock limit.
async function postAttachment(id, body, name) {
  const multipart = new Response(body);
  const bytes = Buffer.from(await multipart.arrayBuffer());
  const options = {
    method: 'POST', agent: false, signal: AbortSignal.timeout(75 * 60 * 1000),
    headers: { 'Content-Type': multipart.headers.get('content-type'), 'Content-Length': bytes.length },
  };
  console.log(`Gitee upload started: ${name}`);
  await new Promise((resolve, reject) => {
    const req = https.request(`${gitee}/${id}/attach_files`, options, response => {
      response.resume();
      if (response.statusCode >= 200 && response.statusCode < 300) resolve();
      else reject(Object.assign(new Error(`Gitee upload ${name}: HTTP ${response.statusCode}`), {
        retryable: response.statusCode === 429 || response.statusCode >= 500,
      }));
    });
    const progress = setInterval(() => {
      console.log(`Gitee ${name}: ${req.socket?.bytesWritten || 0} bytes sent (multipart ${bytes.length})`);
    }, 30000);
    req.on('close', () => clearInterval(progress));
    req.on('error', error => reject(Object.assign(new Error(`Gitee upload ${name}: ${error.code || error.name}`), {
      retryable: ['ETIMEDOUT', 'ECONNRESET', 'EPIPE', 'ABORT_ERR'].includes(error.code),
    })));
    req.setTimeout(180000, () => req.destroy(Object.assign(new Error(), { code: 'ETIMEDOUT' })));
    // Respect backpressure so the progress counter follows the actual transfer.
    function* chunks() {
      for (let i = 0; i < bytes.length; i += 65536) yield bytes.subarray(i, i + 65536);
    }
    Readable.from(chunks()).pipe(req);
  });
}

async function upload(id, asset, token, attachments) {
  const file = await request(`${github}/assets/${asset.id}`, { binary: true });
  if (file.size !== asset.size) throw new Error(`Incomplete download: ${asset.name}`);
  if (asset.digest) {
    const hash = createHash('sha256');
    for await (const chunk of file.stream()) hash.update(chunk);
    if (`sha256:${hash.digest('hex')}` !== asset.digest) throw new Error(`Digest mismatch: ${asset.name}`);
  }
  const body = new FormData();
  body.set('access_token', token);
  body.set('file', file, asset.name);
  try {
    await postAttachment(id, body, asset.name);
  } catch (error) {
    if (!error.retryable) throw error;
    if (!missingAssets([asset], await attachments()).length) return;
    console.warn(`${error.message}. Retrying missing attachment once.`);
    await postAttachment(id, body, asset.name);
  }
}

function releaseCommit(release, upstream) {
  const tag = release.tag_name;
  const commit = tagFromRefs(upstream, `refs/tags/${tag}`)?.commit;
  if (!commit) throw new Error(`Unverified release tag: ${tag}`);
  if (release.draft || !release.assets.length || release.assets.some(asset => asset.state !== 'uploaded')) {
    throw new Error(`${tag}: release or attachments not ready`);
  }
  if (tag === 'preview' && !release.body?.includes(commit)) {
    throw new Error('Preview release does not match the current preview tag');
  }
  return commit;
}

async function syncRelease(release, upstream, mirror, token, catalog) {
  const tag = release.tag_name;
  const commit = releaseCommit(release, upstream);
  if (token && tagFromRefs(mirror, `refs/tags/${tag}`)?.commit !== commit) {
    throw new Error(`Unverified release tag: ${tag}`);
  }
  const metadata = {
    tag_name: tag, name: release.name || tag, prerelease: release.prerelease,
    body: release.body?.replace(/\r\n/g, '\n').trim() || release.html_url,
  };
  const url = `${gitee}/tags/${encodeURIComponent(tag)}`;
  // Gitee returns HTTP 404 or a successful JSON null for a missing release.
  let existing = catalog ? catalog.get(tag) : await request(url, { optional: true });
  if (existing && existing.tag_name !== tag) throw new Error(`Gitee returned a different release for ${tag}`);
  if (!matches(existing, metadata)) {
    console.log(`${tag}: ${existing ? 'update' : 'create'} release at ${commit}`);
    if (token) {
      const body = new URLSearchParams({ ...metadata, access_token: token });
      if (!existing) body.set('target_commitish', commit);
      existing = await request(existing ? `${gitee}/${existing.id}` : gitee, {
        method: existing ? 'PATCH' : 'POST', body,
      });
    }
  }
  const attachments = () => listAll(`${gitee}/${existing.id}/attach_files`);
  const missing = missingAssets(release.assets, existing ? await attachments() : []);
  // Transfer the two Android ABIs independently. Recheck ambiguous writes before failing.
  for (let i = 0; i < missing.length; i += 2) {
    const batch = missing.slice(i, i + 2);
    const results = await Promise.allSettled(batch.map(async asset => {
      console.log(`${tag}: upload ${asset.name} (${asset.size} bytes)`);
      if (token) await upload(existing.id, asset, token, attachments);
    }));
    const failed = results.filter(result => result.status === 'rejected');
    if (failed.length && missingAssets(batch, await attachments()).length) {
      throw new Error(failed.map(result => result.reason.message).join('; '));
    }
  }
  if (!token) return;
  const confirmed = await request(url);
  if (!matches(confirmed, metadata) || missingAssets(release.assets, await attachments()).length) {
    throw new Error(`${tag}: Gitee release or attachments incomplete after sync`);
  }
  console.log(`${tag}: verified metadata and ${release.assets.length} attachments by name and size`);
}

async function main() {
  const token = process.env.DRY_RUN === 'true' ? '' : process.env.GITEE_TOKEN;
  if (!process.env.GITEE_TOKEN) console.log('::warning::GITEE_TOKEN missing. Read-only preflight only.');
  const [upstream, before] = await Promise.all([readRefs(source), readRefs(target)]);
  const event = process.env.GITHUB_EVENT_NAME;
  const releases = event === 'push' && token ? [] : await releasesForRun(event, process.env.RELEASE_TAG);
  // Android Preview Build moves its tag before replacing the release and attachments.
  const rolling = releases.find(release => release.tag_name === 'preview');
  const changes = planPush(upstream, before).filter(({ ref }) => ref !== preview || rolling);
  if (changes.some(({ ref }) => ref === preview)) releaseCommit(rolling, upstream);
  for (const { ref, sha } of changes) console.log(`${ref} -> ${sha}`);
  let mirror = before;
  if (token && changes.length) {
    await pushChanges(changes, token);
    mirror = await readRefs(target);
    const updated = refs(mirror);
    if (changes.some(({ ref, sha }) => updated.get(ref) !== sha)) throw new Error('Gitee refs incomplete after push');
  }
  // A per-tag lookup for every historical release exhausts Gitee's anonymous quota.
  const catalog = releases.length > 2
    ? new Map((await listAll(gitee)).map(release => [release.tag_name, release]))
    : null;
  const failures = [];
  for (const release of releases) {
    try {
      await syncRelease(release, upstream, mirror, token, catalog);
    } catch (error) {
      console.error(`${release.tag_name}: ${error.message}`);
      failures.push(release.tag_name);
    }
  }
  if (failures.length) throw new Error(`Gitee sync failed for: ${failures.join(', ')}`);
  const status = token ? 'complete' : 'read-only preflight (no writes)';
  const summary = `Gitee sync: ${status}. Changed refs: ${changes.length}. Releases checked: ${releases.length}.`;
  console.log(summary);
  if (process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY, summary + '\n');
}

if (require.main === module) {
  main().catch(error => {
    console.error(error.message);
    process.exitCode = 1;
  });
}

module.exports = { planPush, pushChanges, readRefs, releasesForRun, syncRelease };
