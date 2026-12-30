#!/usr/bin/env node
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { appendFileSync, existsSync, readFileSync } from 'node:fs';
import { resolve } from 'node:path';

const BASE = 'origin/main';

const input = JSON.parse(readFileSync(0, 'utf8'));
const git = (...args) => execFileSync('git', args, { cwd: input.cwd, encoding: 'utf8' }).trim();

const codeChange = () => {
  const files = git('diff', '--raw', '--no-abbrev', '--no-renames', `${BASE}...HEAD`, '--', ':/', ':(top,exclude)*.md');
  return files && createHash('sha256').update(files).digest('hex');
};

// 워크트리마다 따로 두지 않도록 공용 .git에 둔다.
const recordPath = () => resolve(input.cwd, git('rev-parse', '--git-common-dir'), 'doc-reviewed');

const isReviewed = (change) =>
  existsSync(recordPath()) && readFileSync(recordPath(), 'utf8').split('\n').includes(change);

// 커밋 메시지에 적힌 'git push'를 명령으로 보지 않는다.
const withoutText = (command) =>
  command
    .replace(/<<-?\s*(['"]?)(\w+)\1[\s\S]*?\n\s*\2(?=\s|$)/g, '')
    .replace(/'[^']*'|"(?:\\.|[^"\\])*"/g, '');

const deny = (reason) => {
  console.log(
    JSON.stringify({
      hookSpecificOutput: {
        hookEventName: 'PreToolUse',
        permissionDecision: 'deny',
        permissionDecisionReason: reason,
      },
    }),
  );
};

const checkPush = () => {
  const command = withoutText(input.tool_input.command);
  if (!/\bgit\s+push\b/.test(command)) {
    return;
  }

  // 훅은 명령보다 먼저 실행되므로, 같은 명령에서 바뀔 HEAD를 볼 수 없다.
  if (/\bgit\s+(commit|merge|rebase|cherry-pick|revert|am|pull|reset|switch|checkout)\b/.test(command)) {
    deny('커밋이나 브랜치를 바꾸는 명령과 git push를 나눠서 실행한다. 한 명령으로 묶으면 push할 변경의 문서 검토 여부를 확인할 수 없다.');
    return;
  }

  const change = codeChange();
  if (!change || isReviewed(change)) {
    return;
  }

  deny(`push할 코드 변경이 문서 검토를 받지 않았다.

1. doc-reviewer 서브에이전트를 부르고 끝날 때까지 기다린다. 기준 커밋 ${git('merge-base', BASE, 'HEAD')}과, 이번 작업의 계획이 맞으면 PLAN.md 경로만 넘긴다. 작업한 내용이나 고칠 문서를 미리 말하지 않는다.
2. "틀려진 문장"은 직접 확인하고, 맞으면 고쳐서 커밋한 뒤 무엇을 고쳤는지 사용자에게 알린다.
3. "문서에 없는 규칙"과 "결정과 다름"은 push하기 전에 사용자에게 묻는다.
4. 다시 push한다. 문서만 고쳤으면 검토를 되풀이하지 않아도 통과한다.`);
};

const recordReview = () => {
  const change = codeChange();
  if (change && !isReviewed(change)) {
    appendFileSync(recordPath(), `${change}\n`);
  }
};

if (input.hook_event_name === 'SubagentStop') {
  recordReview();
} else {
  checkPush();
}
