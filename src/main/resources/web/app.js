(() => {
    const state = {
        user: null,
        token: localStorage.getItem('qveto_token') || '',
        studentExams: [],
        selectedExamId: null,
        studentHistory: [],
        selectedHistoryIndex: -1,
        adminExams: [],
        selectedAdminExamId: null,
        adminQuestions: [],
        adminResults: [],
        adminStudents: [],
        filteredAdminResults: [],
        selectedAdminResultIdx: -1,
        activeExam: null,
        activeAttemptId: null,
        examQuestions: [],
        selectedAnswers: {},
        flaggedQuestions: new Set(),
        currentIndex: 0,
        remainingSeconds: 0,
        timerHandle: null,
        examActive: false,
        submissionLocked: false,
        lastResultPayload: null,
        filteredResultIndices: [],
        selectedReviewIdx: -1
    };

    const $ = (id) => document.getElementById(id);

    async function api(path, options = {}) {
        const headers = Object.assign({ 'Content-Type': 'application/json' }, options.headers || {});
        if (state.token) {
            headers['X-Session-Token'] = state.token;
        }
        const res = await fetch(path, {
            method: options.method || 'GET',
            headers,
            credentials: 'same-origin',
            body: options.body ? JSON.stringify(options.body) : undefined
        });
        const text = await res.text();
        let data = {};
        try {
            data = text ? JSON.parse(text) : {};
        } catch (e) {
            data = { error: text };
        }
        if (!res.ok) {
            throw new Error(data.error || ('Request failed (' + res.status + ')'));
        }
        return data;
    }

    function showToast(msg, type = 'info') {
        const box = document.createElement('div');
        box.className = 'toast ' + type;
        box.textContent = msg;
        $('toast-container').appendChild(box);
        setTimeout(() => box.remove(), 3500);
    }

    function escapeHtml(str) {
        if (str === null || str === undefined) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;');
    }

    function showView(viewId) {
        document.querySelectorAll('.view').forEach((v) => v.classList.remove('active'));
        $(viewId).classList.add('active');
    }

    // Modal Helpers
    function openModal(title, bodyHtml) {
        $('modal-title').textContent = title;
        $('modal-body').innerHTML = bodyHtml;
        $('modal-backdrop').classList.remove('hidden');
    }

    function closeModal() {
        $('modal-backdrop').classList.add('hidden');
        $('modal-body').innerHTML = '';
    }

    $('modal-close-x').addEventListener('click', closeModal);
    $('modal-backdrop').addEventListener('click', (e) => {
        if (e.target === $('modal-backdrop')) closeModal();
    });

    // Show/Hide Password Toggles
    function bindPasswordToggles(root = document) {
        root.querySelectorAll('.toggle-pass-btn').forEach((btn) => {
            if (btn.dataset.bound) return;
            btn.dataset.bound = '1';
            btn.addEventListener('click', () => {
                const input = $(btn.dataset.target);
                if (!input) return;
                const show = input.type === 'password';
                input.type = show ? 'text' : 'password';
                btn.textContent = show ? 'Hide' : 'Show';
            });
        });
    }

    // Health Check & Auto-Session Check
    async function init() {
        bindPasswordToggles();
        try {
            const health = await api('/api/health');
            const badge = $('db-status-badge');
            const pill = $('student-db-pill');
            if (health.dbConnected) {
                badge.textContent = '● MySQL Database Connected';
                badge.className = 'db-badge online';
                if (pill) {
                    pill.textContent = 'MySQL Live';
                    pill.className = 'pill badge-green';
                }
            } else {
                badge.textContent = '● Offline / Standalone Demo Mode';
                badge.className = 'db-badge offline';
                if (pill) {
                    pill.textContent = 'Standalone Demo';
                    pill.className = 'pill pill-amber';
                }
            }
        } catch (err) {
            $('db-status-badge').textContent = '● Server Connection Error';
        }

        try {
            const me = await api('/api/auth/me');
            if (me && me.user) {
                onAuthenticated(me.user);
                return;
            }
        } catch (_) {
            state.token = '';
            localStorage.removeItem('qveto_token');
        }
        showView('view-login');
    }

    // Login & Register Handlers
    $('demo-admin-btn').addEventListener('click', () => {
        $('login-email').value = 'admin@qveto.com';
        $('login-password').value = 'Admin@123';
        $('login-status').classList.add('hidden');
    });

    $('demo-student-btn').addEventListener('click', () => {
        $('login-email').value = 'student1@qveto.com';
        $('login-password').value = 'Student@123';
        $('login-status').classList.add('hidden');
    });

    $('goto-register-btn').addEventListener('click', () => {
        $('register-status').classList.add('hidden');
        showView('view-register');
    });

    $('goto-login-btn').addEventListener('click', () => {
        $('login-status').classList.add('hidden');
        showView('view-login');
    });

    $('login-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const statusEl = $('login-status');
        statusEl.classList.add('hidden');
        try {
            const data = await api('/api/auth/login', {
                method: 'POST',
                body: {
                    email: $('login-email').value,
                    password: $('login-password').value
                }
            });
            state.token = data.token;
            localStorage.setItem('qveto_token', data.token);
            onAuthenticated(data.user);
            showToast('Signed in as ' + data.user.fullName, 'success');
        } catch (err) {
            statusEl.textContent = err.message;
            statusEl.className = 'alert';
        }
    });

    $('register-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const statusEl = $('register-status');
        statusEl.classList.add('hidden');
        try {
            await api('/api/auth/register', {
                method: 'POST',
                body: {
                    fullName: $('reg-name').value,
                    email: $('reg-email').value,
                    phone: $('reg-phone').value,
                    password: $('reg-password').value,
                    confirmPassword: $('reg-confirm').value
                }
            });
            $('register-form').reset();
            showToast('Account created! Please sign in.', 'success');
            showView('view-login');
        } catch (err) {
            statusEl.textContent = err.message;
            statusEl.className = 'alert';
        }
    });

    function onAuthenticated(user) {
        state.user = user;
        if (user.role === 'ADMIN') {
            $('admin-topbar-name').textContent = 'Admin: ' + user.fullName;
            showView('view-admin');
            loadAdminDashboard();
        } else {
            $('student-topbar-name').textContent = 'Candidate: ' + user.fullName;
            $('student-meta-sub').textContent = 'Candidate Email: ' + user.email + ' | Role: Student';
            showView('view-student');
            loadStudentDashboard();
        }
    }

    async function handleLogout() {
        if (state.examActive && !state.submissionLocked) {
            const ok = confirm('WARNING: You have an active exam in progress!\nLogging out now will ABANDON your attempt. Continue?');
            if (!ok) return;
            await api('/api/attempts/' + state.activeAttemptId + '/abandon', { method: 'POST' }).catch(() => {});
            stopExamTimer();
            state.examActive = false;
        }
        await api('/api/auth/logout', { method: 'POST' }).catch(() => {});
        state.user = null;
        state.token = '';
        localStorage.removeItem('qveto_token');
        $('login-form').reset();
        $('login-password').type = 'password';
        showView('view-login');
    }

    $('student-logout-btn').addEventListener('click', handleLogout);
    $('admin-logout-btn').addEventListener('click', handleLogout);

    // Profile Modal
    function openProfileModal() {
        const u = state.user;
        openModal('My Profile & Account Security', `
            <div class="tabs-bar" style="margin-bottom: 14px;">
                <button type="button" class="tab-btn active" id="prof-tab-info-btn">Profile Details</button>
                <button type="button" class="tab-btn" id="prof-tab-pass-btn">Change Password</button>
            </div>
            <div id="prof-pane-info">
                <div id="prof-info-status" class="alert hidden"></div>
                <form id="prof-info-form" class="form-stack">
                    <div class="field-group">
                        <label>Full Display Name</label>
                        <input id="prof-name" type="text" value="${escapeHtml(u.fullName)}" required>
                    </div>
                    <div class="field-group">
                        <label>Registered Email Address (Permanent)</label>
                        <input type="email" value="${escapeHtml(u.email)}" disabled>
                    </div>
                    <div class="field-group">
                        <label>Contact Phone</label>
                        <input id="prof-phone" type="tel" value="${escapeHtml(u.phone || '')}">
                    </div>
                    <div class="field-group">
                        <label>Role</label>
                        <span class="badge badge-teal" style="width:fit-content;">${escapeHtml(u.role)}</span>
                    </div>
                    <button type="submit" class="btn btn-primary">Save Profile Changes</button>
                </form>
            </div>
            <div id="prof-pane-pass" class="hidden">
                <div id="prof-pass-status" class="alert hidden"></div>
                <form id="prof-pass-form" class="form-stack">
                    <div class="field-group">
                        <label>Current Password</label>
                        <div class="password-wrap">
                            <input id="prof-old-pass" type="password" required>
                            <button type="button" class="btn btn-secondary btn-sm toggle-pass-btn" data-target="prof-old-pass">Show</button>
                        </div>
                    </div>
                    <div class="field-group">
                        <label>New Password (Min. 6 characters)</label>
                        <div class="password-wrap">
                            <input id="prof-new-pass" type="password" required>
                            <button type="button" class="btn btn-secondary btn-sm toggle-pass-btn" data-target="prof-new-pass">Show</button>
                        </div>
                    </div>
                    <div class="field-group">
                        <label>Confirm New Password</label>
                        <div class="password-wrap">
                            <input id="prof-conf-pass" type="password" required>
                            <button type="button" class="btn btn-secondary btn-sm toggle-pass-btn" data-target="prof-conf-pass">Show</button>
                        </div>
                    </div>
                    <button type="submit" class="btn btn-teal">Update Password</button>
                </form>
            </div>
        `);

        bindPasswordToggles($('modal-body'));
        $('prof-tab-info-btn').addEventListener('click', () => {
            $('prof-tab-info-btn').classList.add('active');
            $('prof-tab-pass-btn').classList.remove('active');
            $('prof-pane-info').classList.remove('hidden');
            $('prof-pane-pass').classList.add('hidden');
        });
        $('prof-tab-pass-btn').addEventListener('click', () => {
            $('prof-tab-pass-btn').classList.add('active');
            $('prof-tab-info-btn').classList.remove('active');
            $('prof-pane-pass').classList.remove('hidden');
            $('prof-pane-info').classList.add('hidden');
        });

        $('prof-info-form').addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
                const res = await api('/api/profile/update', {
                    method: 'POST',
                    body: { fullName: $('prof-name').value, phone: $('prof-phone').value }
                });
                state.user = res.user;
                onAuthenticated(state.user);
                closeModal();
                showToast('Profile updated successfully!', 'success');
            } catch (err) {
                const st = $('prof-info-status');
                st.textContent = err.message;
                st.className = 'alert';
            }
        });

        $('prof-pass-form').addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
                await api('/api/profile/password', {
                    method: 'POST',
                    body: {
                        oldPassword: $('prof-old-pass').value,
                        newPassword: $('prof-new-pass').value,
                        confirmPassword: $('prof-conf-pass').value
                    }
                });
                closeModal();
                showToast('Password updated successfully!', 'success');
            } catch (err) {
                const st = $('prof-pass-status');
                st.textContent = err.message;
                st.className = 'alert';
            }
        });
    }

    $('student-profile-btn').addEventListener('click', openProfileModal);
    $('admin-profile-btn').addEventListener('click', openProfileModal);

    // ==================== STUDENT PORTAL ====================
    document.querySelectorAll('[data-student-tab]').forEach((btn) => {
        btn.addEventListener('click', () => {
            document.querySelectorAll('[data-student-tab]').forEach((b) => b.classList.remove('active'));
            btn.classList.add('active');
            const tab = btn.dataset.studentTab;
            $('student-tab-exams').classList.toggle('active', tab === 'exams');
            $('student-tab-history').classList.toggle('active', tab === 'history');
        });
    });

    async function loadStudentDashboard() {
        const [exData, histData] = await Promise.all([
            api('/api/exams'),
            api('/api/history')
        ]);
        state.studentExams = exData.exams || [];
        state.selectedExamId = state.studentExams.length ? state.studentExams[0].examId : null;
        state.studentHistory = histData.history || [];
        state.selectedHistoryIndex = state.studentHistory.length ? 0 : -1;
        renderStudentKpis();
        renderStudentExams();
        renderStudentHistory();
    }

    function renderStudentKpis() {
        $('student-kpi-exams').textContent = state.studentExams.length;
        const count = state.studentHistory.length;
        $('student-kpi-attempts').textContent = count;
        if (count > 0) {
            const avg = state.studentHistory.reduce((acc, r) => acc + Number(r.percentage || 0), 0) / count;
            const passed = state.studentHistory.filter((r) => r.passed).length;
            $('student-kpi-avg').textContent = avg.toFixed(1) + '%';
            $('student-kpi-passrate').textContent = Math.round((passed / count) * 100) + '%';
        } else {
            $('student-kpi-avg').textContent = '0.0%';
            $('student-kpi-passrate').textContent = 'N/A';
        }
    }

    function renderStudentExams() {
        const q = ($('student-exam-search').value || '').trim().toLowerCase();
        const filtered = state.studentExams.filter((ex) =>
            !q || ex.title.toLowerCase().includes(q) || (ex.description && ex.description.toLowerCase().includes(q))
        );
        const tbody = $('student-exams-tbody');
        tbody.innerHTML = '';

        $('student-exams-empty').classList.toggle('hidden', filtered.length > 0);
        if (!filtered.some((e) => e.examId === state.selectedExamId)) {
            state.selectedExamId = filtered.length ? filtered[0].examId : null;
        }

        filtered.forEach((ex) => {
            const tr = document.createElement('tr');
            if (ex.examId === state.selectedExamId) tr.classList.add('selected');
            const linked = Number(ex.linkedQuestionCount ?? ex.totalQuestions ?? 0);
            const qDisplay = linked > 0
                ? `${linked} MCQs`
                : '<span class="badge badge-amber">0 MCQs · Not Ready</span>';
            tr.innerHTML = `
                <td>${ex.examId}</td>
                <td><strong>${escapeHtml(ex.title)}</strong></td>
                <td>${ex.durationMinutes} mins</td>
                <td>${qDisplay}</td>
                <td>${ex.totalMarks} pts</td>
            `;
            tr.addEventListener('click', () => {
                state.selectedExamId = ex.examId;
                renderStudentExams();
            });
            tr.addEventListener('dblclick', () => {
                state.selectedExamId = ex.examId;
                openStudentExamPreview(ex);
            });
            tbody.appendChild(tr);
        });

        const selected = filtered.find((e) => e.examId === state.selectedExamId);
        $('start-exam-btn').disabled = Boolean(selected && Number(selected.linkedQuestionCount ?? 0) === 0);
    }

    $('student-exam-search').addEventListener('input', renderStudentExams);

    function openStudentExamPreview(ex) {
        if (!ex) return showToast('Please select an examination first.', 'error');
        const linked = Number(ex.linkedQuestionCount ?? ex.totalQuestions ?? 0);
        openModal('Examination Details & Syllabus', `
            <h3 style="color:var(--primary);margin-bottom:6px;">${escapeHtml(ex.title)}</h3>
            <div class="kpi-grid-4 compact" style="margin:12px 0;">
                <div class="kpi-mini"><span>Duration</span><strong>${ex.durationMinutes} mins</strong></div>
                <div class="kpi-mini"><span>Questions</span><strong>${linked}</strong></div>
                <div class="kpi-mini"><span>Max Marks</span><strong>${ex.totalMarks}</strong></div>
                <div class="kpi-mini"><span>Passing %</span><strong>${ex.passingPercentage}%</strong></div>
            </div>
            ${linked === 0 ? '<div class="alert">⚠️ No questions are linked to this examination yet. An administrator must add questions before you can start.</div>' : ''}
            <p class="bold small" style="margin-bottom:4px;">Syllabus &amp; Scope:</p>
            <div class="question-prompt" style="font-size:13px;font-weight:400;">${escapeHtml(ex.description || 'Comprehensive MCQ assessment.')}</div>
            <div class="btn-group" style="justify-content:flex-end;">
                <button type="button" class="btn btn-secondary" onclick="document.getElementById('modal-close-x').click()">Close Preview</button>
                <button type="button" id="preview-start-exam-btn" class="btn btn-primary" ${linked === 0 ? 'disabled' : ''}>Start Assessment</button>
            </div>
        `);
        const startFromPreview = $('preview-start-exam-btn');
        if (startFromPreview && linked > 0) {
            startFromPreview.addEventListener('click', () => {
                closeModal();
                $('start-exam-btn').click();
            });
        }
    }

    $('preview-exam-btn').addEventListener('click', () => {
        const ex = state.studentExams.find((e) => e.examId === state.selectedExamId);
        openStudentExamPreview(ex);
    });

    $('start-exam-btn').addEventListener('click', async () => {
        if (!state.selectedExamId) return showToast('Please select an examination to start.', 'error');
        try {
            const data = await api('/api/attempts/start', {
                method: 'POST',
                body: { examId: state.selectedExamId }
            });
            beginExamSession(data);
        } catch (err) {
            showToast(err.message, 'error');
        }
    });

    function renderStudentHistory() {
        const filter = $('student-history-filter').value;
        const q = ($('student-history-search').value || '').trim().toLowerCase();
        const tbody = $('student-history-tbody');
        tbody.innerHTML = '';

        const matchedIndices = [];
        state.studentHistory.forEach((r, idx) => {
            if (filter === 'passed' && !r.passed) return;
            if (filter === 'failed' && r.passed) return;
            if (q) {
                const hay = (r.examTitle + ' ' + r.gradedAt + ' ' + r.resultId).toLowerCase();
                if (!hay.includes(q)) return;
            }
            matchedIndices.push(idx);
        });

        $('student-history-empty').classList.toggle('hidden', matchedIndices.length > 0);
        $('student-history-count').textContent = `Showing ${matchedIndices.length} of ${state.studentHistory.length} recorded attempts`;

        matchedIndices.forEach((idx) => {
            const r = state.studentHistory[idx];
            const tr = document.createElement('tr');
            if (idx === state.selectedHistoryIndex) tr.classList.add('selected');
            tr.innerHTML = `
                <td>${r.resultId}</td>
                <td><strong>${escapeHtml(r.examTitle)}</strong></td>
                <td>${Number(r.score).toFixed(1)}</td>
                <td>${Number(r.totalMarks).toFixed(1)}</td>
                <td>${Number(r.percentage).toFixed(1)}%</td>
                <td><span class="badge ${r.passed ? 'badge-green' : 'badge-red'}">${r.passed ? '✔ PASSED' : '✘ FAILED'}</span></td>
                <td>${escapeHtml(r.gradedAt)}</td>
            `;
            tr.addEventListener('click', () => {
                state.selectedHistoryIndex = idx;
                renderStudentHistory();
            });
            tr.addEventListener('dblclick', () => openAttemptBreakdownModal(r));
            tbody.appendChild(tr);
        });
    }

    $('student-history-filter').addEventListener('change', renderStudentHistory);
    $('student-history-search').addEventListener('input', renderStudentHistory);
    $('student-history-refresh').addEventListener('click', loadStudentDashboard);
    $('student-review-btn').addEventListener('click', () => {
        if (state.selectedHistoryIndex < 0 || !state.studentHistory[state.selectedHistoryIndex]) {
            return showToast('Please select an attempt row to inspect.', 'error');
        }
        openAttemptBreakdownModal(state.studentHistory[state.selectedHistoryIndex]);
    });

    async function openAttemptBreakdownModal(resultObj) {
        try {
            const data = await api(`/api/attempts/${resultObj.attemptId}/review?examId=${resultObj.examId}`);
            const qs = data.questions || [];
            const ans = data.selectedAnswers || {};
            const rowsHtml = qs.map((q, i) => {
                const choice = ans[String(q.questionId)] || '';
                const answered = choice.length > 0;
                const correct = answered && choice.toUpperCase() === q.correctOption.toUpperCase();
                const badgeClass = !answered ? 'badge-gray' : (correct ? 'badge-green' : 'badge-red');
                const badgeText = !answered ? '○ Skipped' : (correct ? '✔ Correct' : '✘ Incorrect');
                return `
                    <tr>
                        <td>${i + 1}</td>
                        <td>${escapeHtml(q.questionText)}</td>
                        <td>${answered ? 'Option ' + escapeHtml(choice) : 'Skipped'}</td>
                        <td>Option ${escapeHtml(q.correctOption)}</td>
                        <td><span class="badge ${badgeClass}">${badgeText}</span></td>
                        <td>${correct ? '+' + Number(q.marks).toFixed(1) : '0.0'}</td>
                    </tr>
                `;
            }).join('');

            openModal(`Performance Breakdown — ${resultObj.examTitle}`, `
                <div class="outcome-banner ${resultObj.passed ? 'passed' : 'failed'}" style="margin-bottom:12px;">
                    ${resultObj.passed ? '🏆 PASSED' : '⚠️ FAILED'} — ${Number(resultObj.score).toFixed(1)} / ${Number(resultObj.totalMarks).toFixed(1)} pts (${Number(resultObj.percentage).toFixed(1)}%)
                </div>
                <div class="table-wrap" style="max-height:320px;overflow-y:auto;">
                    <table class="modern-table">
                        <thead>
                            <tr><th>Q#</th><th>Question</th><th>Candidate</th><th>Key</th><th>Outcome</th><th>Pts</th></tr>
                        </thead>
                        <tbody>${rowsHtml || '<tr><td colspan="6" style="text-align:center;">No questions mapped.</td></tr>'}</tbody>
                    </table>
                </div>
                <div class="btn-group" style="justify-content:flex-end;margin-top:14px;">
                    <button type="button" class="btn btn-secondary btn-sm" onclick="document.getElementById('modal-close-x').click()">Close</button>
                    <button type="button" id="modal-open-full-scorecard-btn" class="btn btn-primary btn-sm">📊 Open Full Scorecard &amp; Rationale</button>
                </div>
            `);
            $('modal-open-full-scorecard-btn').addEventListener('click', () => {
                closeModal();
                displayResultScorecard({
                    result: data.result || resultObj,
                    exam: data.exam || { title: resultObj.examTitle, passingPercentage: 50 },
                    questions: qs,
                    selectedAnswers: ans
                });
            });
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    // ==================== TIMED EXAM ENGINE ====================
    function beginExamSession(payload) {
        state.activeExam = payload.exam;
        state.activeAttemptId = payload.attemptId;
        state.examQuestions = payload.questions || [];
        state.selectedAnswers = Object.assign({}, payload.savedAnswers || {});
        state.flaggedQuestions = new Set();
        state.currentIndex = 0;
        state.examActive = true;
        state.submissionLocked = false;
        state.remainingSeconds = Math.max(60, (state.activeExam.durationMinutes || 15) * 60);

        $('active-exam-title').textContent = state.activeExam.title;
        showView('view-exam');
        renderExamQuestion();
        renderPalette();
        startExamTimer();
    }

    function stopExamTimer() {
        if (state.timerHandle) {
            clearInterval(state.timerHandle);
            state.timerHandle = null;
        }
    }

    function startExamTimer() {
        stopExamTimer();
        updateTimerBadge();
        state.timerHandle = setInterval(() => {
            state.remainingSeconds--;
            updateTimerBadge();
            if (state.remainingSeconds <= 0) {
                stopExamTimer();
                finalizeExamSubmission('AUTO_TIMEOUT');
            }
        }, 1000);
    }

    function updateTimerBadge() {
        const s = Math.max(0, state.remainingSeconds);
        const mins = String(Math.floor(s / 60)).padStart(2, '0');
        const secs = String(s % 60).padStart(2, '0');
        const badge = $('exam-timer-badge');
        badge.textContent = `⏱️ ${mins}:${secs}`;
        badge.className = 'timer-badge';
        if (s <= 30) badge.classList.add('critical');
        else if (s <= 60) badge.classList.add('urgent');
        else if (s <= 300) badge.classList.add('warning');
    }

    function renderExamQuestion() {
        const q = state.examQuestions[state.currentIndex];
        if (!q) return;
        const total = state.examQuestions.length;
        $('exam-q-index').textContent = `Question ${state.currentIndex + 1} of ${total}`;
        $('exam-q-subject').textContent = q.subject || 'General';
        $('exam-q-marks').textContent = Number(q.marks).toFixed(1) + ' pts';
        $('exam-q-text').textContent = q.questionText;

        const chosen = state.selectedAnswers[String(q.questionId)] || '';
        updateAutosaveBadge(Boolean(chosen));

        const opts = [
            ['A', q.optionA],
            ['B', q.optionB],
            ['C', q.optionC],
            ['D', q.optionD]
        ];
        const stack = $('exam-options-list');
        stack.innerHTML = '';
        opts.forEach(([key, label]) => {
            const div = document.createElement('label');
            div.className = 'option-card' + (chosen === key ? ' selected' : '');
            div.innerHTML = `
                <input type="radio" name="mcq-opt" value="${key}" ${chosen === key ? 'checked' : ''} ${state.submissionLocked ? 'disabled' : ''}>
                <span><strong>${key}.</strong> ${escapeHtml(label)}</span>
            `;
            div.addEventListener('click', () => {
                if (!state.submissionLocked) selectExamOption(key);
            });
            stack.appendChild(div);
        });

        $('exam-prev-btn').disabled = state.currentIndex <= 0 || state.submissionLocked;
        const nextBtn = $('exam-next-btn');
        if (state.currentIndex === total - 1) {
            nextBtn.textContent = 'Review & Submit';
            nextBtn.className = 'btn btn-success';
        } else {
            nextBtn.textContent = 'Next →';
            nextBtn.className = 'btn btn-primary';
        }

        const flagBtn = $('exam-flag-btn');
        if (state.flaggedQuestions.has(q.questionId)) {
            flagBtn.textContent = '★ Flagged for Review';
            flagBtn.style.background = '#fef3c7';
            flagBtn.style.color = '#b45309';
        } else {
            flagBtn.textContent = '🚩 Flag for Review';
            flagBtn.style.background = '';
            flagBtn.style.color = '';
        }

        updateExamProgress();
        renderPalette();
    }

    function updateAutosaveBadge(saved) {
        const badge = $('exam-autosave-badge');
        badge.textContent = saved ? '● Saved' : '○ Cleared';
        badge.className = 'autosave-badge ' + (saved ? 'saved' : 'cleared');
    }

    function updateExamProgress() {
        const total = state.examQuestions.length;
        const answered = Object.keys(state.selectedAnswers).length;
        const flagged = state.flaggedQuestions.size;
        const pct = total ? Math.round((answered / total) * 100) : 0;
        $('exam-progress-fill').style.width = pct + '%';
        $('exam-progress-label').textContent = `Answered: ${answered} of ${total} (${pct}%)${flagged ? ' | ⭐ Flagged: ' + flagged : ''}`;
    }

    function renderPalette() {
        const grid = $('palette-grid');
        grid.innerHTML = '';
        let ansCount = 0;
        state.examQuestions.forEach((q, idx) => {
            const isAns = Boolean(state.selectedAnswers[String(q.questionId)]);
            const isFlag = state.flaggedQuestions.has(q.questionId);
            const isCur = idx === state.currentIndex;
            if (isAns) ansCount++;

            const btn = document.createElement('button');
            btn.type = 'button';
            btn.className = 'palette-btn' + (isCur ? ' current' : (isFlag ? ' flagged' : (isAns ? ' answered' : '')));
            btn.textContent = (isFlag && isAns ? '★' : (isFlag ? '⚑' : (isAns ? '✓' : ''))) + (idx + 1);
            btn.disabled = state.submissionLocked;
            btn.addEventListener('click', () => {
                if (!state.submissionLocked) {
                    state.currentIndex = idx;
                    renderExamQuestion();
                }
            });
            grid.appendChild(btn);
        });
        const left = Math.max(0, state.examQuestions.length - ansCount);
        $('palette-summary-text').textContent = `${ansCount}/${state.examQuestions.length} Ans | ${state.flaggedQuestions.size} Flagged | ${left} Left`;
    }

    async function selectExamOption(key) {
        if (state.submissionLocked || !state.examActive) return;
        const q = state.examQuestions[state.currentIndex];
        state.selectedAnswers[String(q.questionId)] = key;
        renderExamQuestion();
        await api(`/api/attempts/${state.activeAttemptId}/answer`, {
            method: 'POST',
            body: { questionId: q.questionId, selectedOption: key }
        }).catch(() => {});
    }

    async function clearCurrentOption() {
        if (state.submissionLocked || !state.examActive) return;
        const q = state.examQuestions[state.currentIndex];
        delete state.selectedAnswers[String(q.questionId)];
        renderExamQuestion();
        await api(`/api/attempts/${state.activeAttemptId}/answer`, {
            method: 'POST',
            body: { questionId: q.questionId, selectedOption: '' }
        }).catch(() => {});
    }

    function toggleCurrentFlag() {
        if (state.submissionLocked || !state.examActive) return;
        const q = state.examQuestions[state.currentIndex];
        if (state.flaggedQuestions.has(q.questionId)) state.flaggedQuestions.delete(q.questionId);
        else state.flaggedQuestions.add(q.questionId);
        renderExamQuestion();
    }

    $('exam-prev-btn').addEventListener('click', () => {
        if (state.currentIndex > 0 && !state.submissionLocked) {
            state.currentIndex--;
            renderExamQuestion();
        }
    });

    $('exam-next-btn').addEventListener('click', () => {
        if (state.submissionLocked) return;
        if (state.currentIndex >= state.examQuestions.length - 1) {
            confirmManualSubmit();
        } else {
            state.currentIndex++;
            renderExamQuestion();
        }
    });

    $('exam-clear-btn').addEventListener('click', clearCurrentOption);
    $('exam-flag-btn').addEventListener('click', toggleCurrentFlag);
    $('exam-submit-btn').addEventListener('click', confirmManualSubmit);
    $('exam-abandon-btn').addEventListener('click', confirmAbandonExam);

    function confirmAbandonExam() {
        if (state.submissionLocked || !state.examActive) return;
        openModal('Abandon In-Progress Assessment?', `
            <div class="alert">⚠️ Exiting without submitting will discard this session. Abandoned attempts are NOT recorded in Assessment History.</div>
            <p class="small muted" style="margin:12px 0 16px;">Are you sure you want to leave <strong>${escapeHtml(state.activeExam ? state.activeExam.title : 'this exam')}</strong>?</p>
            <div class="btn-group" style="justify-content:flex-end;">
                <button type="button" class="btn btn-secondary" onclick="document.getElementById('modal-close-x').click()">Continue Exam</button>
                <button type="button" id="modal-confirm-abandon-btn" class="btn btn-danger">Yes, Exit Without Submitting</button>
            </div>
        `);
        $('modal-confirm-abandon-btn').addEventListener('click', async () => {
            closeModal();
            state.submissionLocked = true;
            state.examActive = false;
            stopExamTimer();
            try {
                if (state.activeAttemptId) {
                    await api(`/api/attempts/${state.activeAttemptId}/abandon`, { method: 'POST' });
                }
            } catch (_) {}
            showToast('Assessment exited without submitting.', 'info');
            showView('view-student');
            loadStudentDashboard();
        });
    }

    $('jump-unanswered-btn').addEventListener('click', () => {
        const size = state.examQuestions.length;
        for (let off = 1; off <= size; off++) {
            const idx = (state.currentIndex + off) % size;
            if (!state.selectedAnswers[String(state.examQuestions[idx].questionId)]) {
                state.currentIndex = idx;
                renderExamQuestion();
                return;
            }
        }
        showToast('All questions have been answered!', 'success');
    });

    $('jump-flagged-btn').addEventListener('click', () => {
        const size = state.examQuestions.length;
        for (let off = 1; off <= size; off++) {
            const idx = (state.currentIndex + off) % size;
            if (state.flaggedQuestions.has(state.examQuestions[idx].questionId)) {
                state.currentIndex = idx;
                renderExamQuestion();
                return;
            }
        }
        showToast('No questions are currently flagged for review.', 'info');
    });

    function confirmManualSubmit() {
        if (state.submissionLocked) return;
        const total = state.examQuestions.length;
        const ans = Object.keys(state.selectedAnswers).length;
        const left = Math.max(0, total - ans);
        const flagged = state.flaggedQuestions.size;

        openModal('Confirm Final Assessment Submission', `
            <div class="kpi-grid-4 compact" style="margin-bottom:14px;">
                <div class="kpi-mini"><span>Total</span><strong>${total}</strong></div>
                <div class="kpi-mini"><span>Answered</span><strong class="text-green">${ans}</strong></div>
                <div class="kpi-mini"><span>Unanswered</span><strong class="text-red">${left}</strong></div>
                <div class="kpi-mini"><span>Flagged</span><strong style="color:#d97706;">${flagged}</strong></div>
            </div>
            ${left > 0 ? `<div class="alert">⚠️ You still have ${left} unanswered question(s).</div>` : ''}
            <p class="small muted" style="margin-bottom:16px;">Once submitted, your assessment locks immediately and answers cannot be changed.</p>
            <div class="btn-group" style="justify-content:flex-end;">
                <button type="button" class="btn btn-secondary" onclick="document.getElementById('modal-close-x').click()">Continue Reviewing</button>
                <button type="button" id="modal-confirm-submit-btn" class="btn btn-danger">Submit Assessment Now</button>
            </div>
        `);
        $('modal-confirm-submit-btn').addEventListener('click', () => {
            closeModal();
            finalizeExamSubmission('MANUAL');
        });
    }

    async function finalizeExamSubmission(submissionType) {
        if (state.submissionLocked) return;
        state.submissionLocked = true;
        state.examActive = false;
        stopExamTimer();

        if (submissionType === 'AUTO_TIMEOUT') {
            showToast('Time expired (00:00)! Assessment locked and auto-submitted.', 'error');
        }

        try {
            const resultData = await api(`/api/attempts/${state.activeAttemptId}/submit`, {
                method: 'POST',
                body: {
                    examId: state.activeExam.examId,
                    answers: state.selectedAnswers,
                    submissionType
                }
            });
            displayResultScorecard(resultData);
        } catch (err) {
            showToast('Submission failed: ' + err.message, 'error');
        }
    }

    // Keyboard shortcuts during timed exam
    document.addEventListener('keydown', (e) => {
        if (!$('view-exam').classList.contains('active') || state.submissionLocked || !$('modal-backdrop').classList.contains('hidden')) {
            return;
        }
        const key = e.key.toUpperCase();
        if (key === 'A' || key === '1') selectExamOption('A');
        else if (key === 'B' || key === '2') selectExamOption('B');
        else if (key === 'C' && !e.ctrlKey) {
            if (e.shiftKey) clearCurrentOption();
            else selectExamOption('C');
        }
        else if (key === '3') selectExamOption('C');
        else if (key === 'D' || key === '4') selectExamOption('D');
        else if (key === 'F') toggleCurrentFlag();
        else if (e.key === 'ArrowLeft' && state.currentIndex > 0) {
            state.currentIndex--;
            renderExamQuestion();
        } else if (e.key === 'ArrowRight' && state.currentIndex < state.examQuestions.length - 1) {
            state.currentIndex++;
            renderExamQuestion();
        }
    });

    window.addEventListener('beforeunload', (e) => {
        if (state.examActive && !state.submissionLocked) {
            e.preventDefault();
            e.returnValue = '';
        }
    });

    // ==================== RESULT SCORECARD ====================
    function displayResultScorecard(payload) {
        state.lastResultPayload = payload;
        const r = payload.result;
        const ex = payload.exam;

        $('result-topbar-title').textContent = 'Scorecard: ' + ex.title;
        const banner = $('result-status-banner');
        banner.className = 'outcome-banner ' + (r.passed ? 'passed' : 'failed');
        banner.textContent = r.passed
            ? '🏆 CONGRATULATIONS! YOU HAVE PASSED THIS EXAMINATION'
            : '⚠️ ASSESSMENT RESULT: PASSING CRITERIA NOT MET';

        $('result-candidate-meta').textContent = `Candidate: ${state.user.fullName} (${state.user.email}) | Attempt #${r.attemptId} | Graded: ${r.gradedAt} | Status: ${r.passed ? 'PASS' : 'FAIL'}`;
        $('kpi-score').textContent = `${Number(r.score).toFixed(1)} / ${Number(r.totalMarks).toFixed(1)} pts`;
        $('kpi-percentage').textContent = `${Number(r.percentage).toFixed(1)}% (Min. ${Number(ex.passingPercentage).toFixed(1)}%)`;
        $('kpi-accuracy').textContent = `${r.correctCount} Correct | ${r.incorrectCount} Incorrect`;
        $('kpi-outcome').textContent = r.passed ? 'PASSED' : 'FAILED';
        $('kpi-outcome').className = 'kpi-value ' + (r.passed ? 'text-green' : 'text-red');

        const pct = Math.min(100, Math.max(0, Math.round(r.percentage)));
        $('result-threshold-fill').style.width = pct + '%';
        $('result-threshold-fill').style.background = r.passed ? 'var(--success)' : 'var(--danger)';
        $('result-threshold-label').textContent = `${Number(r.percentage).toFixed(1)}% (Required: ${Number(ex.passingPercentage).toFixed(1)}%)`;

        $('result-filter-select').value = 'all';
        $('result-search-input').value = '';
        renderResultReviewTable();
        showView('view-result');
    }

    function renderResultReviewTable() {
        if (!state.lastResultPayload) return;
        const qs = state.lastResultPayload.questions || [];
        const ans = state.lastResultPayload.selectedAnswers || {};
        const filter = $('result-filter-select').value;
        const query = ($('result-search-input').value || '').trim().toLowerCase();

        state.filteredResultIndices = [];
        const tbody = $('result-review-tbody');
        tbody.innerHTML = '';

        qs.forEach((q, idx) => {
            const choice = ans[String(q.questionId)] || '';
            const answered = choice.length > 0;
            const correct = answered && choice.toUpperCase() === q.correctOption.toUpperCase();

            if (filter === 'correct' && !(answered && correct)) return;
            if (filter === 'incorrect' && !(answered && !correct)) return;
            if (filter === 'skipped' && answered) return;
            if (query) {
                const hay = (q.questionText + ' ' + q.subject + ' ' + q.optionA + ' ' + q.optionB + ' ' + q.optionC + ' ' + q.optionD).toLowerCase();
                if (!hay.includes(query)) return;
            }
            state.filteredResultIndices.push(idx);
        });

        $('result-review-empty').classList.toggle('hidden', state.filteredResultIndices.length > 0);
        $('result-filter-status').textContent = `Showing ${state.filteredResultIndices.length} of ${qs.length} questions`;

        if (!state.filteredResultIndices.includes(state.selectedReviewIdx)) {
            state.selectedReviewIdx = -1;
            $('result-inspect-btn').disabled = true;
        }

        state.filteredResultIndices.forEach((qIdx, rowPos) => {
            const q = qs[qIdx];
            const choice = ans[String(q.questionId)] || '';
            const answered = choice.length > 0;
            const correct = answered && choice.toUpperCase() === q.correctOption.toUpperCase();

            const tr = document.createElement('tr');
            if (rowPos === state.selectedReviewIdx) tr.classList.add('selected');
            tr.innerHTML = `
                <td>${qIdx + 1}</td>
                <td>${escapeHtml(q.questionText)}</td>
                <td>${answered ? 'Option ' + escapeHtml(choice) : 'None (Skipped)'}</td>
                <td>Option ${escapeHtml(q.correctOption)}</td>
                <td><span class="badge ${!answered ? 'badge-gray' : (correct ? 'badge-green' : 'badge-red')}">${!answered ? '○ Skipped' : (correct ? '✔ Correct' : '✘ Incorrect')}</span></td>
                <td>${correct ? '+' + Number(q.marks).toFixed(1) : '0.0'}</td>
            `;
            tr.addEventListener('click', () => {
                state.selectedReviewIdx = rowPos;
                $('result-inspect-btn').disabled = false;
                renderResultReviewTable();
            });
            tr.addEventListener('dblclick', () => openQuestionInspector(rowPos));
            tbody.appendChild(tr);
        });
    }

    $('result-filter-select').addEventListener('change', renderResultReviewTable);
    $('result-search-input').addEventListener('input', renderResultReviewTable);
    $('result-inspect-btn').addEventListener('click', () => {
        if (state.selectedReviewIdx >= 0) openQuestionInspector(state.selectedReviewIdx);
    });

    function openQuestionInspector(displayPos) {
        const qs = state.lastResultPayload.questions;
        const ans = state.lastResultPayload.selectedAnswers || {};
        const qIdx = state.filteredResultIndices[displayPos];
        const q = qs[qIdx];
        const choice = ans[String(q.questionId)] || '';
        const answered = choice.length > 0;
        const isCorrect = answered && choice.toUpperCase() === q.correctOption.toUpperCase();

        const rationale = isCorrect
            ? `Accurate! Option ${q.correctOption} is the authoritative answer for '${q.subject}'. Full credit awarded (+${Number(q.marks).toFixed(1)} pts).`
            : (!answered
                ? `Question was skipped. The correct answer is Option ${q.correctOption}. Review this concept in your study materials.`
                : `Incorrect selection. You chose Option ${choice}, but the correct answer is Option ${q.correctOption}. Review ${q.subject} principles.`);

        const optHtml = ['A', 'B', 'C', 'D'].map((ltr) => {
            const txt = q['option' + ltr];
            const isUser = answered && ltr === choice.toUpperCase();
            const isKey = ltr === q.correctOption.toUpperCase();
            const cls = isKey ? 'inspect-opt correct' : (isUser && !isCorrect ? 'inspect-opt wrong' : 'inspect-opt');
            const tags = (isUser ? ' <strong>[👉 Your Choice]</strong>' : '') + (isKey ? ' <strong class="text-green">[✔ Correct Answer]</strong>' : '');
            return `<div class="${cls}"><strong>Option ${ltr}:</strong> ${escapeHtml(txt)}${tags}</div>`;
        }).join('');

        openModal(`Question #${qIdx + 1} of ${qs.length} (${q.subject})`, `
            <p class="bold" style="font-size:15px;margin-bottom:12px;">${escapeHtml(q.questionText)}</p>
            ${optHtml}
            <div class="question-prompt" style="font-size:13px;font-weight:400;margin-top:12px;">
                <strong>💡 Conceptual Rationale:</strong><br>${escapeHtml(rationale)}
            </div>
            <div class="exam-nav-row">
                <div class="btn-group">
                    <button type="button" id="insp-prev-btn" class="btn btn-secondary btn-sm" ${displayPos <= 0 ? 'disabled' : ''}>← Previous</button>
                    <button type="button" id="insp-next-btn" class="btn btn-secondary btn-sm" ${displayPos >= state.filteredResultIndices.length - 1 ? 'disabled' : ''}>Next →</button>
                </div>
                <button type="button" class="btn btn-primary btn-sm" onclick="document.getElementById('modal-close-x').click()">Close Review</button>
            </div>
        `);

        $('insp-prev-btn').addEventListener('click', () => openQuestionInspector(displayPos - 1));
        $('insp-next-btn').addEventListener('click', () => openQuestionInspector(displayPos + 1));
    }

    $('result-summary-btn').addEventListener('click', () => {
        if (!state.lastResultPayload) return;
        const r = state.lastResultPayload.result;
        const ex = state.lastResultPayload.exam;
        const skipped = Math.max(0, r.totalQuestions - r.answeredCount);
        openModal('Official Candidate Scorecard Summary', `
            <div class="outcome-banner ${r.passed ? 'passed' : 'failed'}" style="margin-bottom:14px;">
                ${r.passed ? 'PASSED' : 'FAILED'} — ${escapeHtml(ex.title)}
            </div>
            <p class="small"><strong>Attempt Reference:</strong> #${r.attemptId}</p>
            <p class="small"><strong>Score Earned:</strong> ${Number(r.score).toFixed(1)} / ${Number(r.totalMarks).toFixed(1)} pts (${Number(r.percentage).toFixed(1)}%)</p>
            <p class="small"><strong>Correct Answers:</strong> ${r.correctCount} of ${r.totalQuestions}</p>
            <p class="small"><strong>Incorrect Answers:</strong> ${r.incorrectCount}</p>
            <p class="small" style="margin-bottom:14px;"><strong>Skipped Questions:</strong> ${skipped}</p>
            <p class="muted small">Result certified and recorded in system repository.</p>
        `);
    });

    $('result-print-btn').addEventListener('click', () => {
        window.print();
    });

    window.addEventListener('beforeunload', (e) => {
        if (state.examActive && !state.submissionLocked) {
            e.preventDefault();
            e.returnValue = '';
        }
    });

    $('result-return-btn').addEventListener('click', () => {
        if (state.user && state.user.role === 'ADMIN') {
            showView('view-admin');
            loadAdminDashboard();
        } else {
            showView('view-student');
            loadStudentDashboard();
        }
    });

    // ==================== ADMIN PORTAL ====================
    function switchAdminTab(tab) {
        document.querySelectorAll('[data-admin-tab]').forEach((b) => {
            b.classList.toggle('active', b.dataset.adminTab === tab);
        });
        $('admin-tab-exams').classList.toggle('active', tab === 'exams');
        $('admin-tab-questions').classList.toggle('active', tab === 'questions');
        $('admin-tab-results').classList.toggle('active', tab === 'results');
        $('admin-tab-candidates').classList.toggle('active', tab === 'candidates');
    }

    document.querySelectorAll('[data-admin-tab]').forEach((btn) => {
        btn.addEventListener('click', () => switchAdminTab(btn.dataset.adminTab));
    });

    async function loadAdminDashboard() {
        const [exData, qData, resData, studData] = await Promise.all([
            api('/api/exams'),
            api('/api/questions'),
            api('/api/admin/results'),
            api('/api/admin/students')
        ]);
        state.adminExams = exData.exams || [];
        state.adminQuestions = qData.questions || [];
        state.adminResults = resData.results || [];
        state.adminStudents = studData.students || [];

        $('admin-kpi-exams').textContent = state.adminExams.length;
        $('admin-kpi-questions').textContent = state.adminQuestions.length;
        $('admin-kpi-students').textContent = state.adminStudents.length;
        if (state.adminResults.length) {
            const passed = state.adminResults.filter((r) => r.passed).length;
            $('admin-kpi-passrate').textContent = Math.round((passed / state.adminResults.length) * 100) + '%';
        } else {
            $('admin-kpi-passrate').textContent = 'N/A';
        }

        // Sync Subject Dropdown
        const subjSelect = $('admin-q-subject-filter');
        const prevSubj = subjSelect.value;
        const subjects = [...new Set(state.adminQuestions.map((q) => q.subject).filter(Boolean))];
        subjSelect.innerHTML = '<option value="All Subjects">All Subjects</option>' +
            subjects.map((s) => `<option value="${escapeHtml(s)}">${escapeHtml(s)}</option>`).join('');
        if (subjects.includes(prevSubj)) subjSelect.value = prevSubj;

        // Sync Exam Dropdown in Analytics
        const examSelect = $('admin-res-exam-filter');
        const prevExam = examSelect.value;
        const titles = [...new Set([
            ...state.adminExams.map((e) => e.title),
            ...state.adminResults.map((r) => r.examTitle)
        ].filter(Boolean))];
        examSelect.innerHTML = '<option value="All Examinations">All Examinations</option>' +
            titles.map((t) => `<option value="${escapeHtml(t)}">${escapeHtml(t)}</option>`).join('');
        if (titles.includes(prevExam)) examSelect.value = prevExam;

        renderAdminExams();
        renderAdminQuestions();
        renderAdminResults();
        renderAdminStudents();
    }

    function renderAdminExams() {
        const q = ($('admin-exam-search').value || '').trim().toLowerCase();
        const stFilter = $('admin-exam-status-filter').value;
        const filtered = state.adminExams.filter((ex) => {
            if (stFilter === 'Active' && !ex.active) return false;
            if (stFilter === 'Inactive' && ex.active) return false;
            if (q && !ex.title.toLowerCase().includes(q) && !String(ex.examId).includes(q)) return false;
            return true;
        });

        const tbody = $('admin-exams-tbody');
        tbody.innerHTML = '';
        $('admin-exams-empty').classList.toggle('hidden', filtered.length > 0);

        filtered.forEach((ex) => {
            const tr = document.createElement('tr');
            if (ex.examId === state.selectedAdminExamId) tr.classList.add('selected');
            const linkedCount = Number(ex.linkedQuestionCount ?? 0);
            const qBadgeClass = linkedCount === 0 ? 'badge-amber' : 'badge-teal';
            const qLabel = linkedCount === 0
                ? `0 / ${ex.totalQuestions} · Needs Questions`
                : `${linkedCount} / ${ex.totalQuestions}`;
            tr.innerHTML = `
                <td>${ex.examId}</td>
                <td><strong>${escapeHtml(ex.title)}</strong></td>
                <td>${ex.durationMinutes}</td>
                <td><span class="badge ${qBadgeClass}">${qLabel}</span></td>
                <td>${ex.totalMarks}</td>
                <td>${ex.passingPercentage}%</td>
                <td><span class="badge ${ex.active ? 'badge-green' : 'badge-red'}">${ex.active ? 'Active' : 'Inactive'}</span></td>
            `;
            tr.addEventListener('click', () => {
                state.selectedAdminExamId = ex.examId;
                renderAdminExams();
            });
            tr.addEventListener('dblclick', () => {
                state.selectedAdminExamId = ex.examId;
                openExamQuestionsModal(ex.examId);
            });
            tbody.appendChild(tr);
        });
    }

    $('admin-exam-search').addEventListener('input', renderAdminExams);
    $('admin-exam-status-filter').addEventListener('change', renderAdminExams);
    $('admin-refresh-exams-btn').addEventListener('click', loadAdminDashboard);

    $('admin-manage-exam-q-btn').addEventListener('click', () => {
        if (!state.selectedAdminExamId) return showToast('Select an exam row first.', 'error');
        openExamQuestionsModal(state.selectedAdminExamId);
    });

    async function openExamQuestionsModal(examId) {
        try {
            const data = await api(`/api/exams/${examId}/questions`);
            const exam = data.exam;
            const linked = data.questions || [];
            const linkedIds = new Set(linked.map((q) => q.questionId));
            const availableBank = state.adminQuestions.filter((q) => !linkedIds.has(q.questionId));

            const linkedRows = linked.map((q, idx) => `
                <tr>
                    <td>${idx + 1}</td>
                    <td><span class="badge badge-blue">${escapeHtml(q.subject)}</span></td>
                    <td>${escapeHtml(q.questionText)}</td>
                    <td>Option ${escapeHtml(q.correctOption)}</td>
                    <td>${q.marks}</td>
                    <td><button type="button" class="btn btn-danger btn-sm qm-unlink-btn" data-qid="${q.questionId}">Unlink</button></td>
                </tr>
            `).join('');

            const bankOptions = availableBank.length
                ? availableBank.map((q) => `<option value="${q.questionId}">[#${q.questionId} · ${escapeHtml(q.subject)}] ${escapeHtml(q.questionText.slice(0, 70))}</option>`).join('')
                : '<option value="">-- All bank questions are already linked --</option>';

            openModal(`Questions for: ${exam.title}`, `
                <div class="outcome-banner ${linked.length ? 'passed' : 'failed'}" style="margin-bottom:12px;">
                    ${linked.length
                        ? `✔ ${linked.length} question(s) linked to this exam (Target: ${exam.totalQuestions})`
                        : '⚠ No questions linked yet — add or link questions below so students can start this exam.'}
                </div>

                <div class="table-wrap" style="max-height:200px;overflow-y:auto;">
                    <table class="modern-table">
                        <thead><tr><th>#</th><th>Subject</th><th>Question</th><th>Key</th><th>Pts</th><th>Action</th></tr></thead>
                        <tbody>${linkedRows || '<tr><td colspan="6" style="text-align:center;" class="muted">No questions linked to this examination yet.</td></tr>'}</tbody>
                    </table>
                </div>

                <div class="modal-section">
                    <h4>Link Existing Question from Bank</h4>
                    <div id="qm-link-err" class="alert hidden"></div>
                    <div class="toolbar">
                        <select id="qm-bank-select" class="grow">${bankOptions}</select>
                        <button type="button" id="qm-link-btn" class="btn btn-primary btn-sm" ${availableBank.length ? '' : 'disabled'}>+ Link Selected</button>
                    </div>
                </div>

                <div class="modal-section">
                    <h4>Or Author &amp; Add a New Question Directly</h4>
                    <div id="qm-add-err" class="alert hidden"></div>
                    <form id="qm-add-form" class="form-stack">
                        <div class="demo-actions">
                            <div class="field-group"><label>Subject Category</label><input id="qm-subj" type="text" value="Java" required></div>
                            <div class="field-group"><label>Marks</label><input id="qm-marks" type="number" value="10" step="0.5" min="1"></div>
                        </div>
                        <div class="field-group"><label>Question Statement</label><textarea id="qm-text" rows="2" required></textarea></div>
                        <div class="demo-actions">
                            <div class="field-group"><label>Option A</label><input id="qm-a" type="text" required></div>
                            <div class="field-group"><label>Option B</label><input id="qm-b" type="text" required></div>
                        </div>
                        <div class="demo-actions">
                            <div class="field-group"><label>Option C</label><input id="qm-c" type="text" required></div>
                            <div class="field-group"><label>Option D</label><input id="qm-d" type="text" required></div>
                        </div>
                        <div class="demo-actions" style="align-items:end;">
                            <div class="field-group">
                                <label>Correct Option</label>
                                <select id="qm-key"><option>A</option><option>B</option><option>C</option><option>D</option></select>
                            </div>
                            <button type="submit" class="btn btn-teal">Add Question to Exam</button>
                        </div>
                    </form>
                </div>
            `);

            document.querySelectorAll('.qm-unlink-btn').forEach((btn) => {
                btn.addEventListener('click', async () => {
                    const qId = Number(btn.dataset.qid);
                    try {
                        await api(`/api/exams/${examId}/questions/${qId}`, { method: 'DELETE' });
                        showToast('Question unlinked from exam (kept in bank).', 'success');
                        await loadAdminDashboard();
                        openExamQuestionsModal(examId);
                    } catch (err) {
                        showToast(err.message, 'error');
                    }
                });
            });

            const linkBtn = $('qm-link-btn');
            if (linkBtn) {
                linkBtn.addEventListener('click', async () => {
                    const qId = Number($('qm-bank-select').value);
                    if (!qId) return;
                    try {
                        await api(`/api/exams/${examId}/questions`, {
                            method: 'POST',
                            body: { questionId: qId }
                        });
                        showToast('Question linked to exam!', 'success');
                        await loadAdminDashboard();
                        openExamQuestionsModal(examId);
                    } catch (err) {
                        $('qm-link-err').textContent = err.message;
                        $('qm-link-err').className = 'alert';
                    }
                });
            }

            $('qm-add-form').addEventListener('submit', async (e) => {
                e.preventDefault();
                try {
                    await api('/api/questions', {
                        method: 'POST',
                        body: {
                            subject: $('qm-subj').value,
                            questionText: $('qm-text').value,
                            optionA: $('qm-a').value,
                            optionB: $('qm-b').value,
                            optionC: $('qm-c').value,
                            optionD: $('qm-d').value,
                            correctOption: $('qm-key').value,
                            marks: Number($('qm-marks').value),
                            examId
                        }
                    });
                    showToast('New question created and added to exam!', 'success');
                    await loadAdminDashboard();
                    openExamQuestionsModal(examId);
                } catch (err) {
                    $('qm-add-err').textContent = err.message;
                    $('qm-add-err').className = 'alert';
                }
            });
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    $('admin-toggle-exam-btn').addEventListener('click', async () => {
        if (!state.selectedAdminExamId) return showToast('Select an exam row first.', 'error');
        await api(`/api/exams/${state.selectedAdminExamId}/toggle`, { method: 'POST' });
        showToast('Exam status updated.', 'success');
        loadAdminDashboard();
    });

    $('admin-delete-exam-btn').addEventListener('click', async () => {
        const selected = state.adminExams.find((ex) => ex.examId === state.selectedAdminExamId);
        if (!selected) return showToast('Select an exam row first.', 'error');
        if (!window.confirm(`Delete examination "${selected.title}" (ID: ${selected.examId})? Any uniquely linked questions will remain preserved in the reusable Question Bank.`)) {
            return;
        }
        try {
            await api(`/api/exams/${selected.examId}`, { method: 'DELETE' });
            state.selectedAdminExamId = null;
            showToast('Examination deleted (questions kept in Question Bank).', 'success');
            loadAdminDashboard();
        } catch (err) {
            showToast(err.message, 'error');
        }
    });

    function openExamEditorModal(existingExam) {
        const isEdit = Boolean(existingExam);
        openModal(isEdit ? `Edit Examination — ${existingExam.title}` : 'New Examination Configuration', `
            <div id="ce-err" class="alert hidden"></div>
            <form id="ce-form" class="form-stack">
                <div class="field-group">
                    <label>Examination Title</label>
                    <input id="ce-title" type="text" value="${isEdit ? escapeHtml(existingExam.title) : ''}" required>
                </div>
                <div class="field-group">
                    <label>Description &amp; Syllabus</label>
                    <textarea id="ce-desc" rows="3">${isEdit ? escapeHtml(existingExam.description || '') : ''}</textarea>
                </div>
                <div class="demo-actions">
                    <div class="field-group"><label>Duration (Mins)</label><input id="ce-dur" type="number" value="${isEdit ? existingExam.durationMinutes : 30}" min="5" max="300"></div>
                    <div class="field-group"><label>Total Questions</label><input id="ce-q" type="number" value="${isEdit ? existingExam.totalQuestions : 10}" min="1" max="100"></div>
                </div>
                <div class="demo-actions">
                    <div class="field-group"><label>Total Marks</label><input id="ce-marks" type="number" value="${isEdit ? existingExam.totalMarks : 100}" step="0.5"></div>
                    <div class="field-group"><label>Passing %</label><input id="ce-pass" type="number" value="${isEdit ? existingExam.passingPercentage : 50}" step="0.5"></div>
                </div>
                ${isEdit ? '' : `
                <label class="check-inline">
                    <input id="ce-open-qm" type="checkbox" checked>
                    <span>Open Question Manager right after saving to add/link questions</span>
                </label>`}
                <button type="submit" class="btn btn-primary">${isEdit ? 'Save Exam Changes' : 'Save &amp; Publish Exam'}</button>
            </form>
        `);
        $('ce-form').addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
                const openQm = !isEdit && $('ce-open-qm') ? $('ce-open-qm').checked : false;
                const payload = {
                    title: $('ce-title').value,
                    description: $('ce-desc').value,
                    durationMinutes: Number($('ce-dur').value),
                    totalQuestions: Number($('ce-q').value),
                    totalMarks: Number($('ce-marks').value),
                    passingPercentage: Number($('ce-pass').value),
                    active: isEdit ? existingExam.active : true
                };
                const saved = await api(isEdit ? `/api/exams/${existingExam.examId}` : '/api/exams', {
                    method: isEdit ? 'PUT' : 'POST',
                    body: payload
                });
                closeModal();
                showToast(isEdit ? 'Examination updated successfully!' : 'Examination published successfully!', 'success');
                await loadAdminDashboard();
                if (saved.exam && saved.exam.examId) {
                    state.selectedAdminExamId = saved.exam.examId;
                    renderAdminExams();
                    if (openQm) {
                        openExamQuestionsModal(saved.exam.examId);
                    }
                }
            } catch (err) {
                $('ce-err').textContent = err.message;
                $('ce-err').className = 'alert';
            }
        });
    }

    $('admin-create-exam-btn').addEventListener('click', () => openExamEditorModal(null));
    $('admin-edit-exam-btn').addEventListener('click', () => {
        const selected = state.adminExams.find((ex) => ex.examId === state.selectedAdminExamId);
        if (!selected) return showToast('Select an exam row first.', 'error');
        openExamEditorModal(selected);
    });

    function renderAdminQuestions() {
        const subj = $('admin-q-subject-filter').value;
        const q = ($('admin-q-search').value || '').trim().toLowerCase();
        const filtered = state.adminQuestions.filter((item) => {
            if (subj !== 'All Subjects' && item.subject.toLowerCase() !== subj.toLowerCase()) return false;
            if (q && !(item.questionText + ' ' + item.subject + ' ' + item.questionId).toLowerCase().includes(q)) return false;
            return true;
        });

        $('admin-q-count').textContent = `Showing ${filtered.length} of ${state.adminQuestions.length} questions`;
        $('admin-questions-empty').classList.toggle('hidden', filtered.length > 0);

        const tbody = $('admin-questions-tbody');
        tbody.innerHTML = '';
        filtered.forEach((item) => {
            const tr = document.createElement('tr');
            tr.innerHTML = `
                <td>${item.questionId}</td>
                <td><span class="badge badge-blue">${escapeHtml(item.subject)}</span></td>
                <td>${escapeHtml(item.questionText)}</td>
                <td>Option ${escapeHtml(item.correctOption)}</td>
                <td>${item.marks}</td>
                <td>
                    <div class="btn-group">
                        <button type="button" class="btn btn-secondary btn-sm qb-view-btn" data-qid="${item.questionId}">View</button>
                        <button type="button" class="btn btn-primary btn-sm qb-edit-btn" data-qid="${item.questionId}">Edit</button>
                        <button type="button" class="btn btn-danger btn-sm qb-del-btn" data-qid="${item.questionId}">Delete</button>
                    </div>
                </td>
            `;
            tbody.appendChild(tr);
        });

        tbody.querySelectorAll('.qb-view-btn').forEach((btn) => {
            btn.addEventListener('click', () => {
                const item = state.adminQuestions.find((x) => x.questionId === Number(btn.dataset.qid));
                if (!item) return;
                const opts = ['A', 'B', 'C', 'D'].map((ltr) => {
                    const isKey = ltr === item.correctOption;
                    return `<div class="inspect-opt ${isKey ? 'correct' : ''}"><strong>Option ${ltr}:</strong> ${escapeHtml(item['option' + ltr])}${isKey ? ' <strong class="text-green">[✔ Key]</strong>' : ''}</div>`;
                }).join('');
                openModal(`Question #${item.questionId} — ${item.subject}`, `
                    <p class="bold" style="margin-bottom:12px;">${escapeHtml(item.questionText)}</p>
                    ${opts}
                    <p class="muted small" style="margin-top:10px;">Marks: ${item.marks}</p>
                `);
            });
        });

        tbody.querySelectorAll('.qb-edit-btn').forEach((btn) => {
            btn.addEventListener('click', () => {
                const item = state.adminQuestions.find((x) => x.questionId === Number(btn.dataset.qid));
                if (item) openQuestionEditorModal(item);
            });
        });

        tbody.querySelectorAll('.qb-del-btn').forEach((btn) => {
            btn.addEventListener('click', async () => {
                const qId = Number(btn.dataset.qid);
                if (!window.confirm(`Delete Question #${qId} permanently from the Question Bank and all linked exams?`)) return;
                try {
                    await api(`/api/questions/${qId}`, { method: 'DELETE' });
                    showToast(`Question #${qId} deleted.`, 'success');
                    loadAdminDashboard();
                } catch (err) {
                    showToast(err.message, 'error');
                }
            });
        });
    }

    $('admin-q-subject-filter').addEventListener('change', renderAdminQuestions);
    $('admin-q-search').addEventListener('input', renderAdminQuestions);
    $('admin-refresh-questions-btn').addEventListener('click', loadAdminDashboard);

    function openQuestionEditorModal(existingQuestion) {
        const isEdit = Boolean(existingQuestion);
        const examOpts = '<option value="0">-- Standalone Question Bank --</option>' +
            state.adminExams.map((e) => `<option value="${e.examId}">${escapeHtml(e.title)} (ID: ${e.examId})</option>`).join('');
        const selectedKey = isEdit ? String(existingQuestion.correctOption || 'A').toUpperCase() : 'A';
        openModal(isEdit ? `Edit Question #${existingQuestion.questionId}` : 'Author New Multiple-Choice Question', `
            <div id="aq-err" class="alert hidden"></div>
            <form id="aq-form" class="form-stack">
                <div class="demo-actions">
                    <div class="field-group"><label>Subject Category</label><input id="aq-subj" type="text" value="${isEdit ? escapeHtml(existingQuestion.subject) : 'Java'}" required></div>
                    <div class="field-group"><label>Marks</label><input id="aq-marks" type="number" value="${isEdit ? existingQuestion.marks : 10}" step="0.5" min="1"></div>
                </div>
                <div class="field-group"><label>Question Statement</label><textarea id="aq-text" rows="2" required>${isEdit ? escapeHtml(existingQuestion.questionText) : ''}</textarea></div>
                <div class="demo-actions">
                    <div class="field-group"><label>Option A</label><input id="aq-a" type="text" value="${isEdit ? escapeHtml(existingQuestion.optionA) : ''}" required></div>
                    <div class="field-group"><label>Option B</label><input id="aq-b" type="text" value="${isEdit ? escapeHtml(existingQuestion.optionB) : ''}" required></div>
                </div>
                <div class="demo-actions">
                    <div class="field-group"><label>Option C</label><input id="aq-c" type="text" value="${isEdit ? escapeHtml(existingQuestion.optionC) : ''}" required></div>
                    <div class="field-group"><label>Option D</label><input id="aq-d" type="text" value="${isEdit ? escapeHtml(existingQuestion.optionD) : ''}" required></div>
                </div>
                <div class="demo-actions">
                    <div class="field-group">
                        <label>Correct Option</label>
                        <select id="aq-key">
                            ${['A', 'B', 'C', 'D'].map((k) => `<option value="${k}"${k === selectedKey ? ' selected' : ''}>${k}</option>`).join('')}
                        </select>
                    </div>
                    ${isEdit ? '' : `
                    <div class="field-group">
                        <label>Link to Exam</label>
                        <select id="aq-exam">${examOpts}</select>
                    </div>`}
                </div>
                <button type="submit" class="btn btn-teal">${isEdit ? 'Save Question Changes' : 'Save Question'}</button>
            </form>
        `);
        $('aq-form').addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
                const payload = {
                    subject: $('aq-subj').value,
                    questionText: $('aq-text').value,
                    optionA: $('aq-a').value,
                    optionB: $('aq-b').value,
                    optionC: $('aq-c').value,
                    optionD: $('aq-d').value,
                    correctOption: $('aq-key').value,
                    marks: Number($('aq-marks').value)
                };
                if (!isEdit && $('aq-exam')) {
                    payload.examId = Number($('aq-exam').value);
                }
                await api(isEdit ? `/api/questions/${existingQuestion.questionId}` : '/api/questions', {
                    method: isEdit ? 'PUT' : 'POST',
                    body: payload
                });
                closeModal();
                showToast(isEdit ? 'Question updated across bank & linked exams!' : 'Question saved to repository!', 'success');
                loadAdminDashboard();
            } catch (err) {
                $('aq-err').textContent = err.message;
                $('aq-err').className = 'alert';
            }
        });
    }

    $('admin-add-question-btn').addEventListener('click', () => openQuestionEditorModal(null));

    function renderAdminResults() {
        const exam = $('admin-res-exam-filter').value;
        const outcome = $('admin-res-outcome-filter').value;
        const bracket = $('admin-res-bracket-filter').value;
        const q = ($('admin-res-search').value || '').trim().toLowerCase();

        state.filteredAdminResults = state.adminResults.filter((r) => {
            if (exam !== 'All Examinations' && r.examTitle.toLowerCase() !== exam.toLowerCase()) return false;
            if (outcome === 'Passed' && !r.passed) return false;
            if (outcome === 'Failed' && r.passed) return false;
            if (bracket === 'Distinction' && r.percentage < 80) return false;
            if (bracket === 'Merit' && (r.percentage < 50 || r.percentage >= 80)) return false;
            if (bracket === 'Needs Attention' && r.percentage >= 50) return false;
            if (q && !(r.studentName + ' ' + r.examTitle + ' ' + r.resultId).toLowerCase().includes(q)) return false;
            return true;
        });

        const count = state.filteredAdminResults.length;
        $('admin-analytics-count').textContent = count + (count === 1 ? ' Submission' : ' Submissions');
        $('admin-results-count').textContent = `Showing ${count} of ${state.adminResults.length} candidate submissions`;
        $('admin-results-empty').classList.toggle('hidden', count > 0);

        if (count === 0) {
            $('admin-analytics-mean').textContent = '0.0%';
            $('admin-analytics-passrate').textContent = '0.0%';
            $('admin-analytics-highest').textContent = '0.0 / 0.0';
        } else {
            const mean = state.filteredAdminResults.reduce((acc, r) => acc + r.percentage, 0) / count;
            const passed = state.filteredAdminResults.filter((r) => r.passed).length;
            const best = state.filteredAdminResults.reduce((a, b) => (b.percentage > a.percentage ? b : a));
            $('admin-analytics-mean').textContent = mean.toFixed(1) + '%';
            $('admin-analytics-passrate').textContent = ((passed / count) * 100).toFixed(1) + '%';
            $('admin-analytics-highest').textContent = `${Number(best.score).toFixed(1)} / ${Number(best.totalMarks).toFixed(1)}`;
        }

        const tbody = $('admin-results-tbody');
        tbody.innerHTML = '';
        state.filteredAdminResults.forEach((r, idx) => {
            const tr = document.createElement('tr');
            if (idx === state.selectedAdminResultIdx) tr.classList.add('selected');
            tr.innerHTML = `
                <td>${r.resultId}</td>
                <td><strong>${escapeHtml(r.studentName)}</strong></td>
                <td>${escapeHtml(r.examTitle)}</td>
                <td>${Number(r.score).toFixed(1)}</td>
                <td>${Number(r.totalMarks).toFixed(1)}</td>
                <td>${Number(r.percentage).toFixed(1)}%</td>
                <td><span class="badge ${r.passed ? 'badge-green' : 'badge-red'}">${r.passed ? '✔ PASSED' : '✘ FAILED'}</span></td>
                <td>${escapeHtml(r.gradedAt)}</td>
            `;
            tr.addEventListener('click', () => {
                state.selectedAdminResultIdx = idx;
                renderAdminResults();
            });
            tr.addEventListener('dblclick', () => openAttemptBreakdownModal(r));
            tbody.appendChild(tr);
        });
    }

    $('admin-res-exam-filter').addEventListener('change', renderAdminResults);
    $('admin-res-outcome-filter').addEventListener('change', renderAdminResults);
    $('admin-res-bracket-filter').addEventListener('change', renderAdminResults);
    $('admin-res-search').addEventListener('input', renderAdminResults);
    $('admin-refresh-results-btn').addEventListener('click', loadAdminDashboard);

    $('admin-res-reset-btn').addEventListener('click', () => {
        $('admin-res-exam-filter').value = 'All Examinations';
        $('admin-res-outcome-filter').value = 'All Outcomes';
        $('admin-res-bracket-filter').value = 'All Scores';
        $('admin-res-search').value = '';
        renderAdminResults();
    });

    $('admin-view-breakdown-btn').addEventListener('click', () => {
        if (state.selectedAdminResultIdx < 0 || !state.filteredAdminResults[state.selectedAdminResultIdx]) {
            return showToast('Please select a submission row first.', 'error');
        }
        openAttemptBreakdownModal(state.filteredAdminResults[state.selectedAdminResultIdx]);
    });

    $('admin-export-csv-btn').addEventListener('click', () => {
        if (!state.filteredAdminResults.length) {
            return showToast('No candidate submissions match the current filter.', 'error');
        }
        const params = new URLSearchParams({
            exam: $('admin-res-exam-filter').value,
            outcome: $('admin-res-outcome-filter').value,
            bracket: $('admin-res-bracket-filter').value,
            q: $('admin-res-search').value
        });
        window.location.href = '/api/admin/results/export?' + params.toString();
        showToast('Downloading filtered CSV report...', 'success');
    });

    function renderAdminStudents() {
        const activity = $('admin-cand-activity-filter').value;
        const q = ($('admin-cand-search').value || '').trim().toLowerCase();
        const filtered = state.adminStudents.filter((s) => {
            const attempts = Number(s.attemptsCount || 0);
            if (activity === 'active' && attempts === 0) return false;
            if (activity === 'pending' && attempts > 0) return false;
            if (q) {
                const hay = (s.fullName + ' ' + s.email + ' ' + (s.phone || '') + ' ' + s.userId).toLowerCase();
                if (!hay.includes(q)) return false;
            }
            return true;
        });

        $('admin-students-count').textContent = `Showing ${filtered.length} of ${state.adminStudents.length} registered candidates`;
        $('admin-students-empty').classList.toggle('hidden', filtered.length > 0);

        const tbody = $('admin-students-tbody');
        tbody.innerHTML = '';
        filtered.forEach((s) => {
            const attempts = Number(s.attemptsCount || 0);
            const avg = attempts > 0 ? Number(s.averagePercentage).toFixed(1) + '%' : '-';
            const best = attempts > 0 ? Number(s.highestPercentage).toFixed(1) + '%' : '-';
            const tr = document.createElement('tr');
            tr.innerHTML = `
                <td>${s.userId}</td>
                <td><strong>${escapeHtml(s.fullName)}</strong></td>
                <td>${escapeHtml(s.email)}</td>
                <td>${escapeHtml(s.phone || '-')}</td>
                <td><span class="badge ${attempts > 0 ? 'badge-blue' : 'badge-gray'}">${attempts}</span></td>
                <td>${s.passedCount || 0}</td>
                <td>${avg}</td>
                <td>${best}</td>
            `;
            tr.addEventListener('dblclick', () => {
                $('admin-res-exam-filter').value = 'All Examinations';
                $('admin-res-outcome-filter').value = 'All Outcomes';
                $('admin-res-bracket-filter').value = 'All Scores';
                $('admin-res-search').value = s.fullName || '';
                switchAdminTab('results');
                renderAdminResults();
            });
            tbody.appendChild(tr);
        });
    }

    $('admin-cand-activity-filter').addEventListener('change', renderAdminStudents);
    $('admin-cand-search').addEventListener('input', renderAdminStudents);
    $('admin-refresh-students-btn').addEventListener('click', loadAdminDashboard);

    init();
})();
