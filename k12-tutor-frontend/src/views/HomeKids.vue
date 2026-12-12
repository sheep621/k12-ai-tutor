<!--
  低学段首页
  - stage1: 胶片式手动轮播，自动生成绘本资源与游戏练习，点击卡片用弹窗学习
  - stage2: 公路闯关地图，按学习路径自动展示资源学习与习题练习
-->
<template>
  <div class="home-kids" :class="'hk-stage' + userStore.stage">
    <template v-if="userStore.stage === 1">
      <span class="deco" style="top:6%;left:8%">☁️</span>
      <span class="deco k-bounce" style="top:12%;right:14%">🌈</span>
      <span class="deco k-bounce" style="top:45%;left:3%">🎈</span>
      <span class="deco k-bounce" style="bottom:22%;right:6%">⭐</span>
    </template>

    <h1 v-if="userStore.stage !== 1" class="map-title">
      {{ userStore.stage === 2 ? stage2Title : `🗺️ ${userStore.currentSubject}闯关地图` }}
    </h1>
    <p class="map-goal" v-if="userStore.stage !== 1 && userStore.stage !== 2 && path">🎯 {{ path.goal }}</p>

    <template v-if="userStore.stage === 1">
      <div v-loading="loading" class="stage1-carousel-wrap">
        <img
          v-for="(animal, index) in animalDecos"
          :key="animal.src"
          class="mini-deco"
          :class="'d' + (index + 1)"
          :src="animal.src"
          alt=""
        />

        <button
          class="nav-animal nav-prev"
          type="button"
          aria-label="下一单元"
          :disabled="activeIndex === 0"
          @click="goNewerCard"
        >
          <img src="@/assets/images/stage1-nav-prev.png" alt="下一单元" />
        </button>

        <section class="film-board" aria-label="学习资源轮播">
          <div class="film-window">
            <div
              v-if="cards.length"
              class="card-track"
              :style="{ transform: `translateX(-${activeIndex * 100}%)` }"
            >
              <button
                v-for="card in cards"
                :key="card.id"
                type="button"
                class="gcompris-card"
                :class="[card.kind, { locked: !card.unlocked, 'with-image-cover': hasUsableImage(card.coverImage) }]"
                :disabled="!card.unlocked"
                @click="openLearningCard(card)"
              >
                <div class="cover-scene" :class="{ 'image-cover-scene': hasUsableImage(card.coverImage) }">
                  <img v-if="hasUsableImage(card.coverImage)" class="chapter-card-image" :src="card.coverImage" alt="" @error="markImageFailed(card.coverImage)" />
                  <template v-else>
                    <span class="cover-sun">☀️</span>
                    <span class="cover-cloud c1">☁️</span>
                    <span class="cover-cloud c2">☁️</span>
                    <span class="cover-main">{{ card.kind === 'storybook' ? '📚' : '🎮' }}</span>
                    <span class="cover-helper">{{ card.kind === 'storybook' ? '🦁' : '⭐' }}</span>
                    <span class="cover-tree">🌳</span>
                    <div class="cover-label">
                      <span v-for="item in card.coverChars" :key="item.index" class="cover-char">
                        <span class="cover-pinyin">{{ item.pinyin }}</span>
                        <span class="cover-hanzi">{{ item.char }}</span>
                      </span>
                    </div>
                  </template>
                  <div v-if="hasUsableImage(card.coverImage)" class="cover-image-caption">
                    <strong>{{ card.title }}</strong>
                    <span v-if="card.titlePinyin">{{ card.titlePinyin }}</span>
                  </div>
                </div>
                <div v-if="!hasUsableImage(card.coverImage)" class="resource-info">
                  <strong>{{ card.title }}</strong>
                  <small>{{ card.progressText }}</small>
                </div>
              </button>
            </div>
            <el-empty v-else description="正在准备今天的学习卡片" />
          </div>
          <img class="film-overlay" src="@/assets/images/stage1-film-frame.png" alt="" />
        </section>

        <button
          class="nav-animal nav-next"
          type="button"
          aria-label="上一单元"
          :disabled="activeIndex >= cards.length - 1"
          @click="goOlderCard"
        >
          <img src="@/assets/images/stage1-nav-next.png" alt="上一单元" />
        </button>
      </div>
    </template>

    <template v-else-if="userStore.stage === 2">
      <div class="stage2-main">
        <aside class="stage2-unit-carousel" aria-label="推荐学习单元">
          <button
            type="button"
            class="stage2-carousel-nav nav-up"
            aria-label="上一单元"
            :disabled="stage2CarouselIndex <= 0"
            @click="goStage2CarouselUp"
          >
            <img src="@/assets/images/stage2-carousel-up.png" alt="上一单元" />
          </button>
          <section class="stage2-car-window" aria-label="车窗资源轮播">
            <img class="stage2-car-panel" src="@/assets/images/stage2-unit-car.png" alt="" />
            <div class="stage2-windshield">
              <div
                v-if="stage2CarouselCards.length"
                class="stage2-card-track"
                :style="{ transform: `translateY(-${stage2CarouselIndex * 100}%)` }"
              >
                <button
                  v-for="card in stage2CarouselCards"
                  :key="card.pathKey"
                  type="button"
                  class="stage2-resource-card"
                  :class="[{ selected: card.index === stage2CarouselIndex }]"
                  @click="openStage2CarouselCard(card)"
                >
                  <div class="stage2-card-cover">
                    <img v-if="card.image" class="stage2-chapter-card-image" :src="card.image" alt="" />
                    <span class="stage2-card-badge">{{ card.typeLabel }}</span>
                    <strong>{{ card.chapterTitle }}</strong>
                  </div>
                </button>
              </div>
              <el-empty v-else description="资源生成中" />
            </div>
          </section>
          <button
            type="button"
            class="stage2-carousel-nav nav-down"
            aria-label="下一单元"
            :disabled="stage2CarouselIndex >= stage2CarouselCards.length - 1"
            @click="goStage2CarouselDown"
          >
            <img src="@/assets/images/stage2-carousel-down.png" alt="下一单元" />
          </button>
        </aside>

        <section v-loading="loading" class="stage2-road-wrap" aria-label="学习闯关地图">
          <div v-if="stage2VictoryVisible" class="stage2-confetti" aria-hidden="true">
            <span v-for="i in 42" :key="i" :style="{ '--i': i, '--x': (i * 29) % 100, '--d': i % 8 }">🎉</span>
          </div>
          <div class="stage2-road-board">
            <div
              v-for="(unit, index) in stage2RoadUnits"
              :key="unit.unitId"
              class="road-step"
              :class="stage2UnitClass(unit, index)"
              :style="{ left: unit.x + '%', top: unit.y + '%' }"
            >
              <span class="road-step-label" :title="unit.fullTitle">{{ unit.title }}</span>
              <button type="button" class="road-step-btn" @click="openStage2Unit(unit, index)">
                {{ unit.kind === 'resource' ? '学' : '练' }}
              </button>
            </div>
            <div
              v-if="stage2MapFocusUnit"
              class="stage2-car"
              :style="{ left: stage2MapFocusUnit.x + '%', top: stage2MapFocusUnit.y + '%' }"
              aria-hidden="true"
            >
              🚗
            </div>
          </div>
          <el-empty v-if="!loading && !stage2RoadUnits.length" description="地图生成中, 稍后再来~" />
        </section>
      </div>

      <div class="stage2-ai-entry">
        <div class="stage2-ai-bubble">点我和AI对话，可以进行功课辅导哦！</div>
        <button type="button" class="stage2-ai-btn" aria-label="打开AI对话" @click="openStage2Chat">
          <img
            src="@/assets/images/stage2-ai-guide.png"
            alt="AI对话助手"
            @mouseenter="speakKidsAiEntry('点我和AI对话，可以进行功课辅导哦！')"
          />
        </button>
      </div>
    </template>

    <template v-else>
      <div v-loading="loading" class="map-wrap">
        <div class="map-rows">
          <div v-for="(row, ri) in nodeRows" :key="ri" class="map-row" :class="{ reverse: ri % 2 === 1 }">
            <div v-for="node in row" :key="node.nodeId" class="node-cell">
              <div class="node-link" />
              <button class="node-btn" :class="nodeClass(node)" @click="openNode(node)">
                <span v-if="node.status === 'done'" class="node-icon">✅</span>
                <span v-else-if="node.status === 'pending'" class="node-icon">🔒</span>
                <span v-else class="node-seq">{{ node.seq }}</span>
              </button>
              <div class="node-title">{{ node.title }}</div>
            </div>
          </div>
        </div>
        <el-empty v-if="!loading && !nodes.length" description="地图生成中, 稍后再来~" />
      </div>
    </template>

    <div v-if="userStore.stage === 1" class="mic-bar">
      <button
        class="mic-img-btn k-bounce"
        type="button"
        aria-label="点我说话，问AI小助手"
        @mouseenter="speakKidsAiEntry('点我说话，问AI小助手')"
        @click="openStage1Chat"
      >
        <img src="@/assets/images/stage1-ai-guide-panda.png" alt="AI小助手" />
      </button>
      <div class="mic-tip" :class="{ 'with-pinyin': userStore.stage === 1 }">
        <span class="mic-pinyin">dian wo shuo hua, wen AI xiao zhu shou</span>
        <span>点我说话，问AI小助手！</span>
      </div>
    </div>

    <el-dialog v-model="dlgVisible" :show-close="true" width="420px" align-center class="node-dialog">
      <template #header>
        <div class="dlg-title">{{ curNode?.seq }}. {{ curNode?.title }}</div>
      </template>
      <div class="dlg-point k-sub" v-if="curNode?.knowledgePoint">📌 {{ curNode.knowledgePoint }}</div>
      <div class="dlg-actions">
        <button v-if="userStore.stage === 1" class="dlg-btn story" @click="startLearn('storybook')">📖 听故事</button>
        <button v-else class="dlg-btn anim" @click="startLearn('video')">🎬 看视频</button>
        <button class="dlg-btn quiz" @click="startLearn('quiz')">🎮 做游戏</button>
      </div>
      <div class="dlg-done" v-if="curNode && curNode.status !== 'done'">
        <el-button link type="success" @click="markDone">✅ 我学会啦, 标记完成</el-button>
      </div>
    </el-dialog>

    <Teleport to="body">
      <div v-if="showConfetti" class="confetti-layer" aria-hidden="true">
        <span v-for="i in 36" :key="i" :style="{ '--i': i, '--x': (i * 37) % 100, '--d': i % 9 }">🎉</span>
      </div>
      <div v-if="showFireworks" class="fireworks-layer" aria-hidden="true">
        <span v-for="i in 3" :key="i" class="firework-burst" :style="{ '--delay': `${(i - 1) * .14}s` }"></span>
      </div>
    </Teleport>

    <el-dialog
      v-model="stage2MediaVisible"
      :show-close="false"
      width="86vw"
      align-center
      :destroy-on-close="true"
      class="stage1-learn-dialog stage2-blue-dialog stage2-media-dialog"
      @close="stopStage2MediaPlayback"
      @closed="resetStage2MediaDialog"
    >
      <div class="learn-shell stage2-shell">
        <header class="learn-top">
          <h2>{{ stage2MediaTitle }}</h2>
          <button type="button" class="close-learn" aria-label="关闭" @click="closeStage2Media">×</button>
        </header>
        <section
          v-loading="stage2MediaLoading"
          :element-loading-text="stage2MediaLoadingText"
          element-loading-background="rgba(238, 249, 255, .94)"
          class="stage2-media-box"
        >
          <div v-if="stage2BilibiliEmbedUrl || stage2MediaUrl" class="stage2-video-stage">
            <iframe
              v-if="stage2BilibiliEmbedUrl"
              ref="stage2BilibiliIframeRef"
              class="stage2-bilibili-player"
              :src="stage2BilibiliEmbedUrl"
              title="B站教学视频播放器"
              allow="autoplay; fullscreen; picture-in-picture"
              allowfullscreen
              referrerpolicy="no-referrer-when-downgrade"
              @load="handleStage2BilibiliPlayerLoad"
            />
            <video
              v-else
              ref="stage2VideoRef"
              class="stage2-video"
              :src="stage2MediaUrl"
              controls
              playsinline
              @play="handleStage2MediaPlay"
              @pause="handleStage2MediaPause"
              @loadedmetadata="handleStage2MediaMetadata"
              @timeupdate="handleStage2MediaTimeUpdate"
              @seeking="handleStage2MediaSeeking"
              @ended="handleStage2MediaEnded"
            />
            <div
              v-if="stage2MediaRequiresWatch && stage2BilibiliEmbedUrl && !stage2MediaCanComplete"
              class="stage2-video-seek-lock"
              aria-label="视频进度锁定"
              @pointerdown.prevent.stop
              @click.prevent.stop
            />
          </div>
          <div v-else class="stage2-video-player">
            <div class="stage2-play-icon">▶</div>
            <div>
              <h3>{{ stage2MediaScene.scene || stage2MediaScene.title || stage2MediaTitle }}</h3>
              <p>{{ stage2MediaScene.narration || stage2MediaScene.content || stage2MediaScene.text || stage2MediaText }}</p>
            </div>
          </div>
          <a
            v-if="stage2BilibiliEmbedUrl"
            class="stage2-video-link"
            :href="stage2MediaResource.url"
            target="_blank"
            rel="noopener"
          >
            播放有问题？去 B 站观看
          </a>
          <div v-if="!stage2BilibiliEmbedUrl && stage2MediaScenes.length > 1" class="stage2-scene-strip">
            <button
              v-for="(scene, index) in stage2MediaScenes"
              :key="index"
              type="button"
              :class="{ active: stage2MediaSceneIndex === index }"
              @click="stage2MediaSceneIndex = index"
            >
              {{ index + 1 }}
            </button>
          </div>
          <div v-if="stage2BilibiliEmbedUrl && stage2MediaRequiresWatch && !stage2MediaCanComplete" class="stage2-watch-actions">
            <button
              type="button"
              class="stage2-watch-confirm"
              @click="confirmStage2BilibiliWatched"
            >
              确认已观看三分之二，去练习
            </button>
          </div>
          <button
            type="button"
            class="stage2-complete-btn"
            :disabled="stage2MediaLoading || (stage2MediaRequiresWatch && !stage2MediaCanComplete)"
            @click="completeStage2Resource"
          >
            {{ stage2MediaCompleteLabel }}
          </button>
        </section>
      </div>
    </el-dialog>

    <el-dialog
      v-model="stage2QuizVisible"
      :show-close="false"
      width="86vw"
      align-center
      class="stage1-learn-dialog stage2-blue-dialog stage2-quiz-dialog"
    >
      <div class="learn-shell stage2-shell">
        <div v-if="stage2QuizFireworks" class="fireworks-layer stage2-quiz-fireworks" aria-hidden="true">
          <span v-for="i in 3" :key="i" class="firework-burst" :style="{ '--delay': `${(i - 1) * .14}s` }"></span>
        </div>
        <header class="learn-top">
          <h2>{{ stage2QuizTitle }}</h2>
          <button type="button" class="close-learn" aria-label="关闭" @click="stage2QuizVisible = false">×</button>
        </header>
        <section v-loading="stage2QuizLoading" class="stage2-media-box stage2-quiz-box">
          <template v-if="stage2QuizResult">
            <div class="stage2-quiz-result">
              <strong>{{ stage2QuizResult.score || 0 }} / {{ stage2QuizResult.total || stage2QuizQuestions.length }}</strong>
              <span>{{ stage2QuizPassed ? (stage2QuizResult.encourage || '练习完成，继续沿着学习路径前进。') : kidsRetryMessage }}</span>
            </div>
            <div class="stage2-quiz-analysis">
              <article
                v-for="(r, i) in stage2QuizResult.results || []"
                :key="r.questionId || i"
                class="stage2-quiz-analysis-item"
                :class="{ wrong: r.correct === false }"
              >
                <b>{{ i + 1 }}. {{ stage2QuestionText(r.questionId) }}</b>
                <span v-if="r.correct === false">正确答案：{{ r.rightAnswer }}</span>
                <p>{{ r.explain || '这道题已经记录到本次练习结果中。' }}</p>
              </article>
            </div>
            <button type="button" class="stage2-complete-btn" @click="stage2QuizVisible = false">回到闯关图</button>
          </template>
          <template v-else>
            <div class="stage2-quiz-progress">{{ stage2QuizIndex + 1 }} / {{ stage2QuizQuestions.length || 1 }}</div>
            <div class="stage2-quiz-question">
              <h3>{{ stage2CurrentQuestion.question || '准备生成练习题...' }}</h3>
              <div v-if="stage2CurrentOptions.length" class="stage2-quiz-options">
                <button
                  v-for="(opt, i) in stage2CurrentOptions"
                  :key="i"
                  type="button"
                  :class="{ picked: stage2QuizAnswer === optionAnswerValue(opt, i) }"
                  @click="stage2QuizAnswer = optionAnswerValue(opt, i)"
                >
                  <span>{{ 'ABCD'[i] || (i + 1) }}</span>
                  <b>{{ cleanStage2OptionLabel(opt) }}</b>
                </button>
              </div>
              <textarea
                v-else
                v-model="stage2QuizAnswer"
                class="stage2-quiz-fill-input"
                rows="3"
                maxlength="300"
                placeholder="请在这里填写答案"
                aria-label="填写本题答案"
                @keydown.enter.exact.prevent="nextStage2QuizQuestion"
              ></textarea>
            </div>
            <button
              type="button"
              class="stage2-complete-btn"
              :disabled="stage2QuizLoading || !String(stage2QuizAnswer).trim()"
              @click="nextStage2QuizQuestion"
            >
              {{ stage2QuizIndex >= stage2QuizQuestions.length - 1 ? '提交练习' : '下一题' }}
            </button>
          </template>
        </section>
      </div>
    </el-dialog>

    <el-dialog
      v-model="learnVisible"
      :show-close="false"
      width="86vw"
      align-center
      class="stage1-learn-dialog"
      @closed="handleLearningDialogClosed"
    >
      <div v-if="learningCard" class="learn-shell" :class="{ 'storybook-shell': learningCard.kind === 'storybook' }">
        <header class="learn-top">
          <h2>{{ learnTitle }}</h2>
          <button type="button" class="close-learn" aria-label="关闭" @click="closeLearningDialog">×</button>
        </header>
        <button v-if="learningCard.kind === 'storybook' || !gameQuizResult" type="button" class="restart-btn" @click="restartLearning">
          <span class="restart-pinyin">cong di yi ge gu shi chong xin xue xi</span>
          <span>从第一个故事重新学习</span>
        </button>
        <button
          v-if="learningCard.kind === 'storybook'"
          type="button"
          class="read-aloud-btn"
          @click="readCurrentStoryPage"
        >
          <span class="read-aloud-pinyin">qing du gei wo ting</span>
          <span>请读给我听</span>
        </button>
        <button
          v-if="learningCard.kind === 'storybook' && pairedGameExists(learningCard)"
          type="button"
          class="direct-game-btn"
          @click="goDirectGameTest"
        >
          <span class="direct-game-pinyin">zhi jie zuo you xi ce shi</span>
          <span>直接做游戏测试</span>
        </button>

        <section v-if="learningCard.kind === 'storybook'" class="storybook-reader">
          <div class="storybook-scene" :style="{ backgroundColor: currentStoryPage.bgColor || '#ffd7e8', '--story-ratio': storyImageRatio }">
            <div class="storybook-art" :class="{ illustrated: hasUsableImage(currentStoryPage.imageUrl) }">
              <img v-if="hasUsableImage(currentStoryPage.imageUrl)" :src="currentStoryPage.imageUrl"
                :alt="currentStoryPage.sceneDesc || learnTitle" @load="captureStoryImageRatio" @error="markImageFailed(currentStoryPage.imageUrl)" />
              <div v-else class="storybook-emoji">{{ currentStoryPage.emoji || '📖' }}</div>
            </div>
          </div>
          <div class="storybook-copy">
            <span v-if="currentStoryPinyin" class="story-pinyin">{{ currentStoryPinyin }}</span>
            <p>{{ currentStoryText }}</p>
          </div>
          <div v-if="storyDonePrompt && storyPageIndex === storyPages.length - 1" class="story-done-panel">
            <strong>故事读完啦！</strong>
            <span>{{ pairedGameAvailable(learningCard) ? '接下来玩一个小游戏，看看你记住了什么。' : '本章节学习资源已完成，正在准备学习评估。' }}</span>
            <button v-if="pairedGameAvailable(learningCard)" type="button" @click="openPairedGame">去玩游戏测试</button>
          </div>
          <div class="learn-actions">
            <button type="button" class="arrow-btn" aria-label="上一页" :disabled="storyPageIndex === 0" @click="prevStoryPage">‹</button>
            <span>{{ storyPageIndex + 1 }} / {{ storyPages.length }}</span>
            <button type="button" class="arrow-btn" aria-label="下一页" @click="nextStoryPage">›</button>
          </div>
        </section>

        <section v-else class="game-reader">
          <template v-if="gameQuizResult">
            <div class="game-result-page">
              <div class="game-result-summary">
                <span v-if="gameQuizPassed" class="game-result-stars">★ ★ ★</span>
                <strong>{{ gameQuizPassed ? '闯关完成！' : '练习结果' }}</strong>
                <b>{{ gameQuizResult.score || 0 }} / {{ gameQuizResult.total || quizQuestions.length }}</b>
                <p>{{ gameQuizPassed ? (gameQuizResult.encourage || '你已经完成全部练习，继续加油！') : kidsRetryMessage }}</p>
              </div>
              <div class="game-result-list" aria-label="全部习题结果">
                <article
                  v-for="(item, index) in gameResultItems"
                  :key="item.questionId || index"
                  class="game-result-item"
                  :class="{ wrong: item.correct === false }"
                >
                  <span v-if="item.questionPinyin" class="game-result-pinyin">{{ item.questionPinyin }}</span>
                  <h3>{{ index + 1 }}. {{ item.question }}</h3>
                  <div class="game-result-answer-row">
                    <span>我的答案：<b>{{ item.myAnswer }}</b></span>
                    <span>正确答案：<b>{{ item.rightAnswer }}</b></span>
                  </div>
                  <p>{{ item.explain || (item.correct === false ? '再看一看正确答案，下次一定会答对。' : '回答正确，真棒！') }}</p>
                </article>
              </div>
              <button type="button" class="game-result-close" @click="closeLearningDialog">完成并返回</button>
            </div>
          </template>
          <template v-else>
            <div class="game-board">
              <div class="game-badge">第 {{ quizIndex + 1 }} 关</div>
              <div class="game-question-copy">
                <span v-if="gameQuestionPinyin" class="game-question-pinyin">{{ gameQuestionPinyin }}</span>
                <h2>{{ gameQuestionText }}</h2>
              </div>
              <div class="game-options graphic-options">
                <button
                  v-for="item in gameOptionTiles"
                  :key="item.index"
                  type="button"
                  :class="{ picked: currentAnswer === item.value }"
                  @click="chooseGameItem(item)"
                >
                  <span class="tile-icon">{{ item.icon }}</span>
                  <span class="tile-copy">
                    <span v-if="item.pinyin" class="tile-pinyin">{{ item.pinyin }}</span>
                    <span class="tile-label">{{ item.label }}</span>
                  </span>
                </button>
              </div>
              <p v-if="gameFeedback" class="game-feedback">{{ gameFeedback }}</p>
            </div>
            <div class="learn-actions">
              <span>{{ quizIndex + 1 }} / {{ quizQuestions.length }}</span>
              <button type="button" class="arrow-btn" aria-label="下一关" :disabled="!currentAnswer" @click="nextGameQuestion">›</button>
            </div>
          </template>
        </section>
      </div>
    </el-dialog>

    <el-dialog
      v-model="stage1ChatVisible"
      :show-close="false"
      width="86vw"
      align-center
      :class="['stage1-learn-dialog', 'stage1-chat-dialog', { 'stage2-blue-dialog': userStore.stage === 2 }]"
      @close="handleStage1ChatClosed"
    >
      <div class="learn-shell chat-shell" :class="{ 'stage2-shell': userStore.stage === 2 }">
        <header class="learn-top">
          <h2 class="chat-heading">
            <span>AI 小助手</span>
            <small v-if="userStore.stage === 1">AI xiao zhu shou</small>
          </h2>
          <button type="button" class="close-learn" aria-label="关闭" @click="closeStage1Chat">×</button>
        </header>
        <section class="kid-chat-box">
          <div ref="kidChatBoxRef" class="kid-chat-messages">
            <div v-for="(m, i) in stage1Messages" :key="i" class="kid-msg" :class="m.role">
              <div class="kid-avatar">{{ m.role === 'user' ? '🧒' : '🤖' }}</div>
              <div class="kid-bubble">
                <span class="kid-bubble-text">{{ m.content }}</span>
                <small v-if="userStore.stage === 1 && kidsMessagePinyin(m.content)" class="kid-bubble-pinyin">{{ m.pinyin || kidsMessagePinyin(m.content) }}</small>
              </div>
            </div>
            <div v-if="stage1Sending && !stage1StreamingReply" class="kid-msg assistant">
              <div class="kid-avatar">🤖</div>
              <div class="kid-bubble">
                <span class="kid-bubble-text">我在想一想...</span>
                <small v-if="userStore.stage === 1" class="kid-bubble-pinyin">wo zai xiang yi xiang...</small>
              </div>
            </div>
          </div>
          <div class="kid-chat-input">
            <button
              type="button"
              class="kid-voice-btn"
              :class="{ listening: stage1Listening }"
              @click="startStage1Voice"
            >
              {{ stage1Listening ? '🔴' : '🎙️' }}
            </button>
            <input v-model="stage1Input" type="text" placeholder="也可以打字问我" @keyup.enter="sendStage1Chat()" />
            <button type="button" class="kid-send-btn" :disabled="stage1Sending" @click="sendStage1Chat()">发送</button>
          </div>
        </section>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { pinyin } from 'pinyin-pro'
import { useUserStore } from '@/stores/user'
import { getCurrentPath, generatePath, updatePathProgress } from '@/api/path'
import { generateStorybook } from '@/api/storybook'
import { generateQuiz, submitQuiz } from '@/api/quiz'
import { refreshProfile } from '@/api/profile'
import { getChapters } from '@/api/knowledge'
import { runEvaluation } from '@/api/evaluation'
import { recordStudy } from '@/api/study'
import { CHAT_UNAVAILABLE_REPLY, createConversation, normalizeChatReply, sendMessageStream } from '@/api/chat'
import { cleanVoice } from '@/api/voice'
import { cancelTtsPlayback, speakWithTts } from '@/composables/ttsPlayer'
import { getResourceDetail } from '@/api/resource'
import {
  ensureJuniorResourcePlan,
  markJuniorResourceLearned,
  markJuniorPracticeDone
} from '@/composables/useJuniorLearningPlan'
import { getJuniorState, markJuniorProgress } from '@/api/junior'

const router = useRouter()
const userStore = useUserStore()
const loading = ref(false)
const path = ref(null)
const dlgVisible = ref(false)
const curNode = ref(null)
const cards = ref([])
const activeIndex = ref(0)
const failedImageUrls = ref(new Set())
const learnVisible = ref(false)
const learningCard = ref(null)
const storyPageIndex = ref(0)
const quizIndex = ref(0)
const currentAnswer = ref('')
const quizAnswers = ref([])
const storyDonePrompt = ref(false)
const storyImageRatio = ref('16 / 9')
const showConfetti = ref(false)
const showFireworks = ref(false)
const gameFeedback = ref('')
const cardOpenedAt = ref(0)
const restartingAttempt = ref(0)
const stage1ChatVisible = ref(false)
const stage1ConversationId = ref(null)
const stage1Messages = ref([])
const stage1Input = ref('')
const stage1Sending = ref(false)
const stage1StreamingReply = ref(false)
const stage1Listening = ref(false)
const kidChatBoxRef = ref(null)
const juniorPlan = ref(null)
const juniorState = ref(null)
let juniorStatePoll = null
const stage2Finishing = ref(false)
const stage2VictoryVisible = ref(false)
const stage2MediaVisible = ref(false)
const stage2MediaLoading = ref(false)
const stage2MediaLoadingText = ref('正在准备教学视频……')
const stage2MediaUnit = ref(null)
const stage2MediaResource = ref(null)
const stage2MediaSceneIndex = ref(0)
const stage2VideoRef = ref(null)
const stage2BilibiliIframeRef = ref(null)
const stage2MediaDuration = ref(0)
const stage2MediaElapsed = ref(0)
const stage2MediaLastAllowedTime = ref(0)
const stage2MediaStarted = ref(false)
const stage2MediaPlaying = ref(false)
const stage2MediaWatchConfirmed = ref(false)
let stage2MediaSeekWarningAt = 0
const stage2QuizVisible = ref(false)
const stage2QuizLoading = ref(false)
const stage2QuizUnit = ref(null)
const stage2QuizData = ref(null)
const stage2QuizIndex = ref(0)
const stage2QuizAnswer = ref('')
const stage2QuizAnswers = ref([])
const stage2QuizResult = ref(null)
const stage2QuizFireworks = ref(false)
const stage2CarouselIndex = ref(0)
const stage2PathCards = ref([])
let stage1Recognition = null
let stage1ChatSession = 0

const nodes = computed(() => path.value?.nodes || [])
const activeCard = computed(() => cards.value[activeIndex.value] || null)
const storageKey = computed(() => `stage1_cards_${userStore.userId}_${userStore.currentSubject}`)
const recordStorageKey = computed(() => `stage1_learning_records_${userStore.userId}_${userStore.currentSubject}`)
const stage2PathStorageKey = computed(() => `stage2_path_cards_${userStore.userId}_${userStore.currentSubject}`)

const stage2RoadPoints = [
  { x: 11, y: 83 },
  { x: 16, y: 76 },
  { x: 27, y: 71 },
  { x: 42, y: 70 },
  { x: 58, y: 69 },
  { x: 75, y: 69 },
  { x: 88, y: 61 },
  { x: 86, y: 52 },
  { x: 75, y: 47 },
  { x: 60, y: 46 },
  { x: 45, y: 48 },
  { x: 30, y: 48 },
  { x: 18, y: 41 },
  { x: 15, y: 33 },
  { x: 25, y: 26 },
  { x: 40, y: 22 },
  { x: 56, y: 23 },
  { x: 73, y: 25 },
  { x: 89, y: 25 }
]

const animalSources = [
  new URL('../assets/images/stage1-deco-25.png', import.meta.url).href,
  new URL('../assets/images/stage1-deco-26.png', import.meta.url).href,
  new URL('../assets/images/stage1-deco-21.png', import.meta.url).href,
  new URL('../assets/images/stage1-deco-22.png', import.meta.url).href
]
const animalDecos = ref(animalSources.map(src => ({ src })))

const nodeRows = computed(() => {
  const rows = []
  for (let i = 0; i < nodes.value.length; i += 4) rows.push(nodes.value.slice(i, i + 4))
  return rows
})

function stage2PathKey(state) {
  if (!state) return ''
  return String(state.chapterId || `${state.subject || userStore.currentSubject}-${state.chapterSeq || 1}`)
}

const selectedStage2PathCard = computed(() => stage2PathCards.value[stage2CarouselIndex.value] || null)
const stage2DisplayedState = computed(() => {
  const selected = selectedStage2PathCard.value
  if (!selected) return juniorState.value
  return selected.pathKey === stage2PathKey(juniorState.value) ? juniorState.value : selected.state
})
const stage2ViewingCurrentPath = computed(() =>
  !selectedStage2PathCard.value || selectedStage2PathCard.value.pathKey === stage2PathKey(juniorState.value)
)

function hasVisibleWorkflowResources(state) {
  return ['READY', 'COMPLETED'].includes(state?.workflowStage) && Boolean(state?.resources?.length)
}

const stage2RoadUnits = computed(() => {
  const displayedState = stage2DisplayedState.value
  if (userStore.stage === 2 && hasVisibleWorkflowResources(displayedState)) {
    return buildStage2StateUnits(displayedState.resources || [], displayedState)
  }
  const plannedSteps = juniorPlan.value?.steps?.length
    ? juniorPlan.value.steps
    : nodes.value.map((node, index) => ({
      stepId: String(node.nodeId ?? node.id ?? index + 1),
      nodeId: String(node.nodeId ?? node.id ?? index + 1),
      priority: index + 1,
      title: node.title || `第${index + 1}站`,
      topic: node.knowledgePoint || node.title || userStore.currentSubject,
      resourceTitle: `${node.knowledgePoint || node.title || userStore.currentSubject}学习资源`,
      resourceDone: node.status === 'done',
      practiceDone: node.status === 'done',
      status: node.status === 'done' ? 'done' : 'resource'
    }))

  const units = plannedSteps.flatMap((step, index) => {
    const stepId = String(step.stepId || step.nodeId || index + 1)
    const topic = step.topic || step.title || userStore.currentSubject
    const resourceDone = Boolean(step.resourceDone || step.practiceDone || step.status === 'practice' || step.status === 'done')
    const practiceDone = Boolean(step.practiceDone || step.status === 'done')
    const base = {
      ...step,
      stepId,
      nodeTitle: step.title || topic,
      topic,
      resourceDone,
      practiceDone
    }
    return [
      {
        unitId: `${stepId}-resource`,
        kind: 'resource',
        step: base,
        title: shortStage2Title(step.resourceTitle || `${topic}资源`),
        fullTitle: step.resourceTitle || `${topic}学习资源`,
        nodeTitle: base.nodeTitle,
        completed: resourceDone
      },
      {
        unitId: `${stepId}-practice`,
        kind: 'practice',
        step: base,
        title: shortStage2Title(`${topic}练习`),
        fullTitle: `${topic}习题练习`,
        nodeTitle: base.nodeTitle,
        completed: practiceDone
      }
    ]
  })

  let blockedByGap = false
  return units.map((unit, index) => {
    const completed = !blockedByGap && unit.completed
    if (!completed) blockedByGap = true
    return {
      ...unit,
      completed,
      ...stage2PointFor(index, units.length)
    }
  })
})

function buildStage2StateUnits(resources, state = juniorState.value) {
  return (resources || []).map((item, index) => {
    const isPractice = item.kind === 'quiz'
    const step = {
      stepId: item.resourceKey || `${item.kind}-${index + 1}`,
      nodeId: String(state?.pathId || state?.chapterId || index + 1),
      title: state?.chapterTitle || item.topic || userStore.currentSubject,
      topic: item.topic || state?.chapterTitle || userStore.currentSubject,
      resourceTitle: item.title,
      resourceType: isPractice ? 'quiz' : 'video',
      resourceId: item.resourceId,
      resourceItem: item,
      resourceDone: Boolean(item.completed),
      practiceDone: Boolean(item.completed),
      status: item.completed ? 'done' : 'resource'
    }
    return {
      unitId: item.resourceKey || `${item.kind}-${index + 1}`,
      kind: isPractice ? 'practice' : 'resource',
      step,
      title: shortStage2Title(item.title || item.topic || state?.chapterTitle || userStore.currentSubject),
      fullTitle: item.title || item.topic || state?.chapterTitle || userStore.currentSubject,
      nodeTitle: state?.chapterTitle || item.topic || userStore.currentSubject,
      completed: Boolean(item.completed),
      ...stage2PointFor(index, resources.length)
    }
  })
}

const stage2ActiveIndex = computed(() => stage2RoadUnits.value.findIndex(unit => !unit.completed))
const activeStage2Unit = computed(() => {
  const index = stage2ActiveIndex.value
  return index >= 0 ? stage2RoadUnits.value[index] : null
})
const stage2MapFocusUnit = computed(() => activeStage2Unit.value)
const stage2MapFocusIndex = computed(() => stage2ActiveIndex.value)
const stage2CarouselCards = computed(() => stage2PathCards.value.map((card, index) => ({
  ...card,
  index,
  typeLabel: `第${card.chapterSeq || index + 1}单元`,
  chapterTitle: card.chapterTitle || `${userStore.currentSubject}学习路径`,
  image: card.chapterCard?.image || ''
})))
const stage2Title = computed(() =>
  stage2DisplayedState.value?.chapterTitle || path.value?.goal || `${userStore.currentSubject}学习闯关`
)
const stage2MediaParsed = computed(() => parseResourceContent(stage2MediaResource.value?.content))
const stage2MediaScenes = computed(() => {
  if (Array.isArray(stage2MediaParsed.value?.script)) return stage2MediaParsed.value.script
  if (Array.isArray(stage2MediaParsed.value?.scenes)) return stage2MediaParsed.value.scenes
  if (Array.isArray(stage2MediaParsed.value?.slides)) return stage2MediaParsed.value.slides
  return []
})
const stage2MediaScene = computed(() => stage2MediaScenes.value[stage2MediaSceneIndex.value] || {})
const stage2BilibiliEmbedUrl = computed(() => {
  const url = String(stage2MediaResource.value?.url || '')
  const match = url.match(/\/video\/(BV[0-9A-Za-z]+)/i)
  if (!match) return ''
  return `https://player.bilibili.com/player.html?bvid=${encodeURIComponent(match[1])}&page=1&high_quality=1&danmaku=0&autoplay=0`
})
const stage2MediaUrl = computed(() => {
  const url = stage2MediaResource.value?.url || stage2MediaResource.value?.fileUrl || ''
  if (!url) return ''
  if (/^(blob:|data:video\/)/i.test(url)) return url
  return /\.(mp4|webm|ogg)(?:[?#].*)?$/i.test(url) ? url : ''
})
const stage2MediaIsVideo = computed(() => Boolean(stage2BilibiliEmbedUrl.value || stage2MediaUrl.value))
const stage2MediaRequiresWatch = computed(() =>
  userStore.stage === 2 && stage2MediaIsVideo.value && !stage2MediaUnit.value?.completed
)
const stage2MediaCanComplete = computed(() => {
  if (!stage2MediaRequiresWatch.value) return true
  if (stage2BilibiliEmbedUrl.value) return stage2MediaWatchConfirmed.value
  return stage2MediaDuration.value > 0 && stage2MediaElapsed.value >= stage2MediaDuration.value * 2 / 3
})
const stage2MediaTitle = computed(() => {
  const title = stage2MediaResource.value?.title || stage2MediaUnit.value?.fullTitle || '教学视频'
  return String(title).replace(/\s*[-—–]\s*视频脚本\s*$/i, '').trim() || '教学视频'
})
function getStage2NextUnit(unit = stage2MediaUnit.value) {
  const currentId = unit?.unitId
  const index = stage2RoadUnits.value.findIndex(item => item.unitId === currentId)
  return index >= 0 ? stage2RoadUnits.value[index + 1] || null : null
}

const stage2MediaCompleteLabel = computed(() => {
  if (stage2MediaRequiresWatch.value && !stage2MediaCanComplete.value) return '观看满三分之二后继续'
  if (!stage2ViewingCurrentPath.value) return '复习完成，返回学习路径'
  const next = getStage2NextUnit()
  if (next?.kind === 'resource') return '我学完了，学习下一个视频'
  if (next?.kind === 'practice') return '我学完了，去做练习'
  return '我学完了，完成本路径'
})
const stage2MediaText = computed(() => {
  const parsed = stage2MediaParsed.value
  if (typeof parsed === 'string') return parsed
  return parsed?.markdown || parsed?.content || `${stage2MediaUnit.value?.step?.topic || userStore.currentSubject}教学视频正在播放。`
})
const stage2QuizQuestions = computed(() => stage2QuizData.value?.questions?.length
  ? stage2QuizData.value.questions
  : [])
const stage2CurrentQuestion = computed(() => stage2QuizQuestions.value[stage2QuizIndex.value] || {})
const stage2CurrentOptions = computed(() => {
  const question = stage2CurrentQuestion.value
  if (question.type === 'judge') return ['对', '错']
  if (question.options?.length) return question.options
  return []
})
const stage2QuizTitle = computed(() => stage2QuizData.value?.title || stage2QuizUnit.value?.fullTitle || '配套练习')

const storyPages = computed(() => learningCard.value?.data?.pages?.length
  ? learningCard.value.data.pages
  : fallbackStoryPages(learningCard.value?.topic || userStore.currentSubject))
const currentStoryPage = computed(() => storyPages.value[storyPageIndex.value] || {})
const hasUsableImage = (url) => Boolean(url) && !failedImageUrls.value.has(url)
function captureStoryImageRatio(event) {
  const image = event?.target
  if (!image?.naturalWidth || !image?.naturalHeight) return
  storyImageRatio.value = `${image.naturalWidth} / ${image.naturalHeight}`
}
function markImageFailed(url) {
  if (!url || failedImageUrls.value.has(url)) return
  const next = new Set(failedImageUrls.value)
  next.add(url)
  failedImageUrls.value = next
}
const currentStoryText = computed(() => {
  const text = currentStoryPage.value.text || currentStoryPage.value.sceneDesc || '我们一起读一读这个知识故事吧。'
  return String(text)
    .replace(/（拼音：[^）]*）/g, '')
    .replace(/\([A-Za-zāáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜü\s'-]+\)/g, '')
    .trim()
})
const currentStoryPinyin = computed(() => {
  const stored = String(currentStoryPage.value.pinyin || '').trim()
  if (stored) return stored
  const text = currentStoryText.value
  return /[\u4e00-\u9fff]/.test(text) ? pinyin(text, { toneType: 'none' }) : ''
})

// 对话消息统一在汉字下方展示无声调拼音，兼容智能体实时返回的内容。
function kidsMessagePinyin(text) {
  const value = String(text || '').trim()
  return /[\u4e00-\u9fff]/.test(value) ? pinyin(value, { toneType: 'none' }) : ''
}

const quizQuestions = computed(() => learningCard.value?.data?.questions?.length
  ? learningCard.value.data.questions
  : fallbackQuiz(learningCard.value?.topic || userStore.currentSubject).questions)
const currentQuestion = computed(() => quizQuestions.value[quizIndex.value] || {})
const currentOptions = computed(() => {
  if (currentQuestion.value.type === 'judge') return ['对', '错']
  if (currentQuestion.value.options?.length) return currentQuestion.value.options
  return ['我会了', '再听一次']
})
const learnTitle = computed(() => learningCard.value?.title || learningCard.value?.topic || '快乐学习')
const gameQuestionText = computed(() => String(currentQuestion.value?.question || `${learningCard.value?.topic || userStore.currentSubject}小游戏`)
  .replace(/（拼音：[^）]*）/g, '')
  .trim())
const gameQuestionPinyin = computed(() => gameTextPinyin(gameQuestionText.value))
const gameOptionTiles = computed(() => currentOptions.value.map((opt, index) => ({
  index,
  label: cleanOptionLabel(opt),
  pinyin: gameTextPinyin(cleanOptionLabel(opt)),
  value: answerValueForOption(opt, index),
  icon: optionIcon(opt, index)
})))
const gameQuizResult = computed(() => learningCard.value?.kind === 'game'
  ? learningCard.value.quizResult || null
  : null)
const kidsRetryMessage = '请继续学习本节内容后再练习一次'
function quizPassesKidsRule(result) {
  const results = Array.isArray(result?.results) ? result.results : []
  // 后端 total 是题目总分，不一定是题数；有逐题结果时按题数计算正确率。
  const total = results.length || Number(result?.total || 0)
  const correct = results.length
    ? results.filter(item => item.correct === true).length
    : Number(result?.score || 0)
  return total > 0 && correct * 100 >= total * 60
}
const gameQuizPassed = computed(() => quizPassesKidsRule(gameQuizResult.value))
const stage2QuizPassed = computed(() => quizPassesKidsRule(stage2QuizResult.value))
const gameResultItems = computed(() => quizQuestions.value.map((question, index) => {
  const questionId = question.questionId
  const result = gameQuizResult.value?.results?.find(item => String(item.questionId) === String(questionId))
    || gameQuizResult.value?.results?.[index]
    || {}
  const submitted = quizAnswers.value.find(item => String(item.questionId) === String(questionId))
    || quizAnswers.value[index]
    || {}
  const myAnswer = displayGameAnswer(question, submitted.answer)
  const rightAnswer = displayGameAnswer(question, result.rightAnswer ?? question.answer)
  return {
    questionId,
    question: String(question.question || `第 ${index + 1} 题`),
    questionPinyin: gameTextPinyin(question.question || ''),
    myAnswer: myAnswer || '未作答',
    rightAnswer: rightAnswer || '请查看解析',
    correct: typeof result.correct === 'boolean'
      ? result.correct
      : normalizeGameAnswer(submitted.answer) === normalizeGameAnswer(result.rightAnswer ?? question.answer),
    explain: result.explain || question.explain || ''
  }
}))

function shortStage2Title(text = '') {
  const clean = String(text).replace(/\s+/g, '')
  return clean.length > 10 ? clean.slice(0, 10) : clean
}

function cardStage2Title(text = '') {
  const clean = String(text).replace(/\s+/g, '')
  return clean.length > 10 ? clean.slice(0, 10) : clean
}

function stage2PointFor(index, total) {
  if (!total) return stage2RoadPoints[0]
  if (total === 1) return stage2RoadPoints[0]
  return pointOnStage2Road(index / (total - 1))
}

function pointOnStage2Road(progress) {
  const points = stage2RoadPoints
  const segments = []
  let totalLength = 0
  for (let i = 0; i < points.length - 1; i++) {
    const a = points[i]
    const b = points[i + 1]
    const length = Math.hypot(b.x - a.x, b.y - a.y)
    segments.push({ a, b, length })
    totalLength += length
  }
  let target = Math.max(0, Math.min(1, progress)) * totalLength
  for (const segment of segments) {
    if (target <= segment.length) {
      const t = segment.length ? target / segment.length : 0
      return {
        x: segment.a.x + (segment.b.x - segment.a.x) * t,
        y: segment.a.y + (segment.b.y - segment.a.y) * t
      }
    }
    target -= segment.length
  }
  return points[points.length - 1]
}

function isStage2Locked(index) {
  const unit = stage2RoadUnits.value[index]
  if (!unit || unit.completed || stage2ActiveIndex.value < 0) return false
  if (index <= stage2ActiveIndex.value) return false
  return true
}

function stage2UnitClass(unit, index) {
  return {
    done: unit.completed,
    active: index === stage2MapFocusIndex.value,
    locked: isStage2Locked(index),
    resource: unit.kind === 'resource',
    practice: unit.kind === 'practice'
  }
}

async function openStage2Unit(unit, index) {
  if (isStage2Locked(index)) {
    ElMessage.warning(unit.kind === 'practice' ? '先点前面的“学”，学完后再做对应练习。' : '请按顺序学习，先完成前面的任务。')
    return
  }
  if (unit.kind === 'resource') {
    await openStage2Media(unit)
    return
  }
  await openStage2Quiz(unit)
}

function goStage2CarouselUp() {
  if (stage2CarouselIndex.value <= 0) return
  stage2CarouselIndex.value -= 1
}

function goStage2CarouselDown() {
  if (stage2CarouselIndex.value >= stage2CarouselCards.value.length - 1) return
  stage2CarouselIndex.value += 1
}

async function openStage2CarouselCard(card) {
  stage2CarouselIndex.value = card.index
  ElMessage.success(`已切换到“${card.chapterTitle}”学习路径。`)
}

async function openStage2Quiz(unit) {
  cancelTtsPlayback()
  stage2QuizUnit.value = unit
  stage2QuizData.value = null
  stage2QuizIndex.value = 0
  stage2QuizAnswer.value = ''
  stage2QuizAnswers.value = []
  stage2QuizResult.value = null
  stage2QuizFireworks.value = false
  stage2QuizVisible.value = true
  stage2QuizLoading.value = true
  const topic = unit.step?.topic || unit.step?.title || userStore.currentSubject
  try {
    const persisted = unit.step?.resourceItem?.data
    const data = persisted?.questions?.length
      ? persisted
      : await generateQuiz({
          userId: userStore.userId,
          stage: userStore.stage,
          subject: userStore.currentSubject,
          topic,
          count: 5
        })
    stage2QuizData.value = data?.questions?.length ? data : fallbackQuiz(topic)
  } catch {
    stage2QuizData.value = fallbackQuiz(topic)
  } finally {
    stage2QuizLoading.value = false
  }
}

async function nextStage2QuizQuestion() {
  if (!String(stage2QuizAnswer.value).trim()) return
  const question = stage2CurrentQuestion.value
  stage2QuizAnswers.value.push({
    questionId: question.questionId,
    answer: String(stage2QuizAnswer.value).trim()
  })
  stage2QuizAnswer.value = ''
  if (stage2QuizIndex.value < stage2QuizQuestions.value.length - 1) {
    stage2QuizIndex.value += 1
    return
  }
  stage2QuizLoading.value = true
  try {
    let result
    if (stage2QuizData.value?.quizId) {
      result = await submitQuiz({
        quizId: stage2QuizData.value.quizId,
        userId: userStore.userId,
        answers: stage2QuizAnswers.value
      })
    } else {
      result = buildFallbackStage2QuizResult()
    }
    stage2QuizResult.value = result
    const passed = userStore.stage > 2 || quizPassesKidsRule(result)
    if (!passed) {
      stage2QuizFireworks.value = false
      ElMessage.info(kidsRetryMessage)
      speak(kidsRetryMessage)
      return
    }
    userStore.setPoints(userStore.points + (result?.gainedPoints || 0))
    celebrateStage2Quiz()
    const marked = userStore.stage === 2 && juniorState.value?.workflowStage === 'READY'
      ? await markJuniorProgress({
          userId: userStore.userId,
          stage: 2,
          subject: userStore.currentSubject,
          kind: 'quiz',
          resourceKey: stage2QuizUnit.value?.step?.stepId
        }).catch(() => null)
      : await markJuniorPracticeDone(userStore, stage2QuizUnit.value?.step?.stepId)
    if (marked) {
      if (userStore.stage === 2 && juniorState.value?.workflowStage === 'READY') await loadJuniorState()
      else {
        await prepareStage2Plan()
        await maybeCompleteStage2Round()
      }
      ElMessage.success('练习完成，学习路径已更新。')
    } else {
      ElMessage.warning('练习已提交，但路径进度未更新，请确认前面的学习任务已完成。')
    }
  } catch {
    ElMessage.warning('练习提交失败，请稍后再试。')
  } finally {
    stage2QuizLoading.value = false
  }
}

function stage2QuestionText(questionId) {
  return stage2QuizQuestions.value.find(q => q.questionId === questionId)?.question || '练习题'
}

function optionAnswerValue(opt, index) {
  return String(opt || '').trim() || String(index + 1)
}

function cleanStage2OptionLabel(opt) {
  return String(opt || '')
    .replace(/^[A-D][.、．]\s*/i, '')
    .replace(/^[对错]\s*[.、．]\s*/, '')
    .trim() || '选项'
}

function buildFallbackStage2QuizResult() {
  return {
    score: stage2QuizAnswers.value.length,
    total: stage2QuizQuestions.value.length || stage2QuizAnswers.value.length,
    gainedPoints: stage2QuizAnswers.value.length,
    encourage: '练习完成，继续保持。',
    results: stage2QuizAnswers.value.map((answer, index) => ({
      questionId: answer.questionId,
      correct: true,
      rightAnswer: answer.answer,
      explain: `第 ${index + 1} 题已完成。`
    }))
  }
}

function parseResourceContent(content) {
  if (content == null) return null
  if (typeof content === 'object') return content
  try { return JSON.parse(content) } catch { return content }
}

function isPlayableStage2MediaResource(resource) {
  const url = String(resource?.url || resource?.fileUrl || '').trim()
  return /\/video\/BV[0-9A-Za-z]+/i.test(url)
    || /\.(mp4|webm|ogg)(?:[?#].*)?$/i.test(url)
    || /^(blob:|data:video\/)/i.test(url)
}

function parseStage2VideoDuration(value) {
  if (typeof value === 'number' && Number.isFinite(value) && value > 0) return value
  const text = String(value ?? '').trim()
  if (!text) return 0
  if (/^\d+(?:\.\d+)?$/.test(text)) return Number(text)
  const parts = text.split(':').map(Number)
  if (parts.some(part => !Number.isFinite(part))) return 0
  if (parts.length === 2) return parts[0] * 60 + parts[1]
  if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2]
  return 0
}

function resolveStage2MediaDuration(resource) {
  const content = parseResourceContent(resource?.content)
  const duration = [
    resource?.durationSeconds,
    resource?.duration,
    resource?.metadata?.durationSeconds,
    resource?.metadata?.duration,
    content?.durationSeconds,
    content?.duration
  ].map(parseStage2VideoDuration).find(value => value > 0)
  // B 站 iframe 的真实时长和播放位置不能从跨域页面读取，不能用估算时长伪造进度。
  return duration || (stage2BilibiliEmbedUrl.value ? 0 : 180)
}

function stage2MediaProgressStorageKey() {
  const resourceId = stage2MediaResource.value?.resourceId || stage2MediaUnit.value?.step?.resourceId || stage2MediaUnit.value?.step?.stepId
  if (!resourceId || !userStore.userId) return ''
  return `stage2_video_progress_${userStore.userId}_${userStore.currentSubject || 'all'}_${resourceId}`
}

function saveStage2MediaProgress() {
  const key = stage2MediaProgressStorageKey()
  if (!key || !stage2MediaElapsed.value) return
  try {
    const saved = JSON.parse(localStorage.getItem(key) || '{}')
    localStorage.setItem(key, JSON.stringify({
      ...saved,
      elapsed: stage2MediaElapsed.value,
      duration: stage2MediaDuration.value,
      bilibiliWatchConfirmed: stage2MediaWatchConfirmed.value,
      updatedAt: Date.now()
    }))
  } catch {
    // 浏览器禁用本地存储时，仍保留当前弹窗内的进度。
  }
}

function restoreStage2MediaProgress() {
  const key = stage2MediaProgressStorageKey()
  if (!key) return
  try {
    const saved = JSON.parse(localStorage.getItem(key) || '{}')
    stage2MediaWatchConfirmed.value = saved.bilibiliWatchConfirmed === true
    const elapsed = Number(saved.elapsed)
    const duration = Number(saved.duration)
    if (Number.isFinite(duration) && duration > 0) {
      stage2MediaDuration.value = duration
    }
    if (Number.isFinite(elapsed) && elapsed > 0) {
      stage2MediaElapsed.value = Math.min(elapsed, stage2MediaDuration.value || elapsed)
      stage2MediaLastAllowedTime.value = stage2MediaElapsed.value
    }
  } catch {
    // 忽略损坏的本地记录，从当前视频重新统计。
  }
}

function handleStage2BilibiliPlayerLoad() {
  // iframe 加载完成和获得焦点都不代表视频正在播放。
}

function handleStage2BilibiliMessage(event) {
  if (!stage2BilibiliEmbedUrl.value || !stage2MediaRequiresWatch.value) return
  if (!String(event.origin || '').includes('bilibili.com')) return
  let data = event.data
  if (typeof data === 'string') {
    try { data = JSON.parse(data) } catch { return }
  }
  if (!data || typeof data !== 'object') return
  const type = String(data.type || data.event || data.cmd || '').toLowerCase()
  const payload = data.data && typeof data.data === 'object' ? data.data : data
  if (/pause|stop/.test(type)) {
    stage2MediaPlaying.value = false
    return
  }
  if (/play|playing|start/.test(type)) {
    stage2MediaStarted.value = true
    stage2MediaPlaying.value = true
  }
  const current = Number(payload.currentTime ?? payload.current ?? payload.time)
  const duration = Number(payload.duration ?? payload.totalDuration)
  if (Number.isFinite(duration) && duration > 0) stage2MediaDuration.value = duration
  if (Number.isFinite(current) && current >= 0) {
    stage2MediaStarted.value = true
    stage2MediaElapsed.value = Math.max(stage2MediaElapsed.value, current)
    stage2MediaLastAllowedTime.value = Math.max(stage2MediaLastAllowedTime.value, current)
    saveStage2MediaProgress()
  }
}

function resetStage2MediaProgress() {
  stage2MediaDuration.value = 0
  stage2MediaElapsed.value = 0
  stage2MediaLastAllowedTime.value = 0
  stage2MediaStarted.value = false
  stage2MediaPlaying.value = false
  stage2MediaWatchConfirmed.value = false
  stage2MediaSeekWarningAt = 0
}

function handleStage2MediaMetadata(event) {
  const duration = Number(event?.target?.duration)
  if (Number.isFinite(duration) && duration > 0) stage2MediaDuration.value = duration
  const video = event?.target
  if (video && stage2MediaElapsed.value > 0 && Number(video.currentTime || 0) < 0.5) {
    video.currentTime = Math.min(stage2MediaElapsed.value, stage2MediaDuration.value || stage2MediaElapsed.value)
    stage2MediaLastAllowedTime.value = video.currentTime
  }
}

function handleStage2MediaPlay() {
  stage2MediaStarted.value = true
  stage2MediaPlaying.value = true
}

function handleStage2MediaPause() {
  stage2MediaPlaying.value = false
  saveStage2MediaProgress()
}

function handleStage2MediaTimeUpdate(event) {
  const current = Math.max(0, Number(event?.target?.currentTime || 0))
  stage2MediaElapsed.value = Math.max(stage2MediaElapsed.value, current)
  if (stage2MediaCanComplete.value || current <= stage2MediaLastAllowedTime.value + 0.5) {
    stage2MediaLastAllowedTime.value = current
  }
  stage2MediaStarted.value = true
  saveStage2MediaProgress()
}

function handleStage2MediaSeeking(event) {
  if (!stage2MediaRequiresWatch.value || stage2MediaCanComplete.value) return
  const video = event?.target
  if (!video) return
  if (Math.abs(Number(video.currentTime || 0) - stage2MediaLastAllowedTime.value) < 0.5) return
  video.currentTime = stage2MediaLastAllowedTime.value
  const now = Date.now()
  if (now - stage2MediaSeekWarningAt > 1200) {
    stage2MediaSeekWarningAt = now
    ElMessage.warning('视频学习完成三分之二前不能拖动进度条。')
  }
}

function handleStage2MediaEnded(event) {
  const duration = Number(event?.target?.duration || stage2MediaDuration.value)
  if (Number.isFinite(duration) && duration > 0) {
    stage2MediaDuration.value = duration
    stage2MediaElapsed.value = duration
    stage2MediaLastAllowedTime.value = duration
    stage2MediaPlaying.value = false
    saveStage2MediaProgress()
  }
}

async function openStage2Media(unit) {
  cancelTtsPlayback()
  stage2VideoRef.value?.pause?.()
  stage2MediaUnit.value = unit
  stage2MediaResource.value = null
  stage2MediaSceneIndex.value = 0
  resetStage2MediaProgress()
  stage2MediaVisible.value = true
  stage2MediaLoadingText.value = '正在加载推荐的B站教学视频……'
  stage2MediaLoading.value = true
  try {
    const embedded = unit.step?.resourceItem?.data
    if (unit.step.resourceId) {
      const detail = await getResourceDetail(unit.step.resourceId)
      stage2MediaResource.value = normalizeStage2MediaResource(detail, unit)
    } else if (embedded) {
      stage2MediaResource.value = normalizeStage2MediaResource(embedded, unit)
    } else {
      stage2MediaResource.value = normalizeStage2MediaResource(null, unit)
    }
    if (!isPlayableStage2MediaResource(stage2MediaResource.value)) {
      throw new Error('暂未找到可播放的B站教学视频')
    }
    stage2MediaDuration.value = resolveStage2MediaDuration(stage2MediaResource.value)
    restoreStage2MediaProgress()
  } catch (error) {
    stage2MediaResource.value = null
    resetStage2MediaProgress()
    stage2MediaVisible.value = false
    const message = error?.response?.data?.message || error?.message || '教学视频加载失败'
    ElMessage.error(message)
  } finally {
    stage2MediaLoading.value = false
  }
}

function stopStage2MediaPlayback() {
  // 卸载跨域 iframe/原生 video，确保弹窗开始关闭时声音立即停止。
  cancelTtsPlayback()
  stage2VideoRef.value?.pause?.()
  stage2MediaResource.value = null
}

function closeStage2Media() {
  stopStage2MediaPlayback()
  stage2MediaVisible.value = false
}

function resetStage2MediaDialog() {
  stopStage2MediaPlayback()
  stage2MediaUnit.value = null
  stage2MediaSceneIndex.value = 0
  resetStage2MediaProgress()
}

function persistStage2BilibiliWatchConfirmation() {
  const key = stage2MediaProgressStorageKey()
  if (!key) return
  try {
    const saved = JSON.parse(localStorage.getItem(key) || '{}')
    localStorage.setItem(key, JSON.stringify({
      ...saved,
      bilibiliWatchConfirmed: true,
      updatedAt: Date.now()
    }))
  } catch {
    // 本地存储不可用时仍保留当前弹窗内的确认状态。
  }
}

async function confirmStage2BilibiliWatched() {
  if (!stage2BilibiliEmbedUrl.value || !stage2MediaRequiresWatch.value) return
  stage2MediaWatchConfirmed.value = true
  persistStage2BilibiliWatchConfirmation()
  await completeStage2Resource()
}

function normalizeStage2MediaResource(resource, unit) {
  const topic = unit?.step?.topic || userStore.currentSubject
  return {
    ...(resource || {}),
    type: 'video',
    title: resource?.title || unit?.fullTitle || `${topic}教学视频`,
    content: resource?.content || {
      scenes: [
        { title: `${topic}是什么`, narration: `先看一个短视频，理解${topic}的核心意思。` },
        { title: `${topic}怎么用`, narration: `再跟着例子想一想，什么时候会用到这个知识点。` },
        { title: '准备练习', narration: '看完讲解后，点击下方按钮去完成配套练习。' }
      ]
    }
  }
}

async function completeStage2Resource() {
  const unit = stage2MediaUnit.value
  if (!unit?.step?.stepId) return
  if (!stage2ViewingCurrentPath.value) {
    closeStage2Media()
    return
  }
  if (stage2MediaRequiresWatch.value && !stage2MediaCanComplete.value) {
    ElMessage.warning('请先观看视频总时长的三分之二，再进入下一步练习。')
    return
  }

  // 已完成的视频属于顺序回看，不重复提交进度，也不跳到全局首个未完成节点。
  if (unit.completed) {
    const nextUnit = getStage2NextUnit(unit)
    const nextIndex = stage2RoadUnits.value.findIndex(item => item.unitId === nextUnit?.unitId)
    closeStage2Media()
    await delay(380)
    await nextTick()
    if (nextUnit && nextIndex >= 0) {
      await openStage2Unit(nextUnit, nextIndex)
    } else {
      ElMessage.success('本路径已回看完成。')
    }
    return
  }

  stage2MediaLoading.value = true
  stage2MediaLoadingText.value = '正在记录学习进度……'
  try {
    await recordStudy({
      userId: userStore.userId,
      module: 'stage2-media-resource',
      subject: userStore.currentSubject,
      seconds: 60,
      progress: 100
    })
  } catch {
    // 资源学习记录失败不影响路径推进。
  }
  try {
    const learnedStep = userStore.stage === 2 && juniorState.value?.workflowStage === 'READY'
      ? await markJuniorProgress({
          userId: userStore.userId,
          stage: 2,
          subject: userStore.currentSubject,
          kind: 'video',
          resourceKey: unit.step.stepId
        }).catch(() => null)
      : await markJuniorResourceLearned(userStore, unit.step.stepId)
    if (!learnedStep) {
      ElMessage.warning('请先完成前面的学习任务。')
      return
    }
    closeStage2Media()
    await delay(380)
    if (userStore.stage === 2 && juniorState.value?.workflowStage === 'READY') await loadJuniorState()
    else await prepareStage2Plan()
    await nextTick()
    const nextUnit = activeStage2Unit.value
    const nextIndex = stage2RoadUnits.value.findIndex(item => item.unitId === nextUnit?.unitId)
    if (nextUnit && nextIndex >= 0) {
      ElMessage.success(nextUnit.kind === 'resource' ? '本视频已完成，继续学习下一个视频。' : '视频学习已完成，开始配套练习。')
      await openStage2Unit(nextUnit, nextIndex)
    } else {
      ElMessage.success('本路径的视频学习已全部完成。')
    }
  } finally {
    stage2MediaLoading.value = false
  }
}

function nodeClass(node) {
  return {
    done: node.status === 'done',
    doing: node.status === 'doing',
    pending: node.status === 'pending',
    'k-glow': node.status === 'doing'
  }
}

async function loadPath() {
  loading.value = true
  try {
    if (userStore.stage === 1) {
      await loadJuniorState()
      if (!juniorState.value?.onboardingCompleted || !hasVisibleWorkflowResources(juniorState.value)) {
        path.value = null
        cards.value = []
        return
      }
    }
    if (userStore.stage === 2) {
      await loadJuniorState()
      if (!juniorState.value?.onboardingCompleted || !hasVisibleWorkflowResources(juniorState.value)) {
        path.value = null
        return
      }
      path.value = {
        pathId: juniorState.value.pathId,
        goal: juniorState.value.chapterTitle || `${userStore.currentSubject}学习路径`,
        subject: userStore.currentSubject,
        nodes: [{
          nodeId: juniorState.value.pathId || juniorState.value.chapterId,
          seq: 1,
          title: juniorState.value.chapterTitle,
          knowledgePoint: juniorState.value.chapterTitle,
          resourceType: 'video',
          status: juniorState.value.resources?.every(item => item.completed) ? 'done' : 'doing'
        }]
      }
      return
    }
    let data = await getCurrentPath(userStore.userId, userStore.currentSubject, userStore.stage)
    if (userStore.stage !== 1 && (!data || data.subject !== userStore.currentSubject)) {
      data = await generatePath({
        userId: userStore.userId,
        stage: userStore.stage,
        subject: userStore.currentSubject,
        goal: `${userStore.currentSubject}启蒙之旅`
      })
    }
    path.value = data
    if (userStore.stage === 1) await prepareStage1Cards()
  } catch (e) {
    if (userStore.stage === 1) {
      cards.value = []
      juniorState.value = null
    }
  } finally {
    loading.value = false
  }
}

function loadStage2PathCards() {
  try {
    const saved = JSON.parse(localStorage.getItem(stage2PathStorageKey.value) || '[]')
    stage2PathCards.value = Array.isArray(saved)
      ? saved.filter(card => card?.pathKey && card?.state?.resources?.length)
      : []
  } catch {
    stage2PathCards.value = []
  }
  stage2CarouselIndex.value = Math.max(0, stage2PathCards.value.length - 1)
}

function syncStage2CurrentPath(state, followCurrent = false) {
  if (userStore.stage !== 2 || !hasVisibleWorkflowResources(state)) return
  if (!stage2PathCards.value.length) loadStage2PathCards()
  const pathKey = stage2PathKey(state)
  const selectedKey = stage2PathCards.value[stage2CarouselIndex.value]?.pathKey || ''
  const snapshot = JSON.parse(JSON.stringify({
    ...state,
    workflowStage: state.workflowStage,
    subject: userStore.currentSubject
  }))
  const card = {
    pathKey,
    pathId: state.pathId,
    chapterId: state.chapterId,
    chapterSeq: state.chapterSeq || 1,
    chapterTitle: state.chapterTitle,
    chapterCard: state.chapterCard || {},
    state: snapshot,
    updatedAt: Date.now()
  }
  const next = [...stage2PathCards.value]
  const existing = next.findIndex(item => item.pathKey === pathKey)
  if (existing >= 0) next.splice(existing, 1, card)
  else next.push(card)
  next.sort((a, b) => (a.chapterSeq || 0) - (b.chapterSeq || 0) || (a.updatedAt || 0) - (b.updatedAt || 0))
  stage2PathCards.value = next.slice(-20)
  localStorage.setItem(stage2PathStorageKey.value, JSON.stringify(stage2PathCards.value))
  const keepSelected = selectedKey && stage2PathCards.value.findIndex(item => item.pathKey === selectedKey)
  const currentIndex = stage2PathCards.value.findIndex(item => item.pathKey === pathKey)
  stage2CarouselIndex.value = !followCurrent && keepSelected !== '' && keepSelected >= 0
    ? keepSelected
    : Math.max(0, currentIndex)
}

async function loadJuniorState() {
  if (juniorStatePoll) { clearInterval(juniorStatePoll); juniorStatePoll = null }
  const fetchState = async () => {
    const previousCurrentKey = stage2PathKey(juniorState.value)
    const selectedKey = stage2PathCards.value[stage2CarouselIndex.value]?.pathKey || ''
    const followCurrent = !selectedKey || selectedKey === previousCurrentKey
    juniorState.value = await getJuniorState({ userId: userStore.userId, subject: userStore.currentSubject, stage: userStore.stage }).catch(() => null)
    if (hasVisibleWorkflowResources(juniorState.value)) {
      syncStage2CurrentPath(juniorState.value, followCurrent)
      if (juniorStatePoll) { clearInterval(juniorStatePoll); juniorStatePoll = null }
      return true
    }
    return false
  }
  const ready = await fetchState()
  if (!ready && juniorState.value?.onboardingCompleted) {
    juniorStatePoll = setInterval(async () => {
      const becameReady = await fetchState()
      if (becameReady) await loadPath()
    }, 2500)
  }
}

async function prepareStage2Plan(force = false) {
  if (!path.value?.nodes?.length) {
    juniorPlan.value = null
    return
  }
  try {
    juniorPlan.value = await ensureJuniorResourcePlan(path.value, userStore, { force })
  } catch {
    juniorPlan.value = null
  }
}

async function maybeCompleteStage2Round() {
  if (stage2Finishing.value || !stage2RoadUnits.value.length) return
  if (stage2RoadUnits.value.some(unit => !unit.completed)) return

  stage2Finishing.value = true
  stage2VictoryVisible.value = true
  playStage2VictorySound()
  ElMessage.success('本轮闯关完成，系统正在评估并准备新的学习路线。')
  try {
    await recordStudy({
      userId: userStore.userId,
      module: 'stage2-path-round',
      subject: userStore.currentSubject,
      seconds: 60,
      progress: 100
    })
  } catch {
    // 学习记录失败不阻断下一轮路径生成。
  }
  try {
    await runEvaluation({
      userId: userStore.userId,
      subject: userStore.currentSubject,
      mode: 'overall',
      source: 'stage2-road-complete'
    })
  } catch {
    // 评估接口异常时仍继续刷新画像和路径，避免学生卡在完成页。
  }
  try {
    await refreshProfile({ userId: userStore.userId, subject: userStore.currentSubject })
  } catch {
    // 画像刷新失败时允许继续生成新路径。
  }
  await delay(1200)
  try {
    const nextPath = await generatePath({
      userId: userStore.userId,
      stage: userStore.stage,
      subject: userStore.currentSubject,
      goal: `${userStore.currentSubject}下一轮闯关`
    })
    path.value = nextPath
    await prepareStage2Plan(true)
  } catch {
    ElMessage.warning('新一轮学习路径生成失败，请稍后刷新重试。')
  } finally {
    stage2VictoryVisible.value = false
    stage2Finishing.value = false
  }
}

function delay(ms) {
  return new Promise(resolve => window.setTimeout(resolve, ms))
}

function playStage2VictorySound() {
  const AudioContext = window.AudioContext || window.webkitAudioContext
  if (!AudioContext) return
  try {
    const ctx = new AudioContext()
    const notes = [523.25, 659.25, 783.99]
    notes.forEach((freq, index) => {
      const osc = ctx.createOscillator()
      const gain = ctx.createGain()
      osc.type = 'triangle'
      osc.frequency.setValueAtTime(freq, ctx.currentTime + index * 0.12)
      gain.gain.setValueAtTime(0.0001, ctx.currentTime + index * 0.12)
      gain.gain.exponentialRampToValueAtTime(0.18, ctx.currentTime + index * 0.12 + 0.03)
      gain.gain.exponentialRampToValueAtTime(0.0001, ctx.currentTime + index * 0.12 + 0.22)
      osc.connect(gain)
      gain.connect(ctx.destination)
      osc.start(ctx.currentTime + index * 0.12)
      osc.stop(ctx.currentTime + index * 0.12 + 0.24)
    })
    window.setTimeout(() => ctx.close(), 900)
  } catch {
    // 浏览器阻止自动播放时忽略音效。
  }
}

async function pickTopicFromChapter() {
  try {
    const chapters = await getChapters(userStore.stage, userStore.currentSubject, userStore.textbook, userStore.grade)
    const firstPoint = chapters?.[0]?.points?.[0]
    return firstPoint?.name || chapters?.[0]?.title || ''
  } catch {
    return ''
  }
}

function activeLearningNode() {
  return nodes.value.find(n => n.status === 'doing') || nodes.value.find(n => n.status !== 'done') || nodes.value[0] || null
}

async function prepareStage1Cards(forceNext = false) {
  if (userStore.stage === 1 && hasVisibleWorkflowResources(juniorState.value)) {
    const nodeId = path.value?.nodes?.[0]?.nodeId || ''
    const chapter = juniorState.value.chapterTitle || userStore.currentSubject
    const resources = juniorState.value.resources || []
    const groups = new Map()
    resources.forEach(item => {
      const pairKey = String(item.pairIndex ?? Math.ceil(Number(item.sequence || 1) / 2))
      if (!groups.has(pairKey)) groups.set(pairKey, { pairKey, story: null, game: null })
      const group = groups.get(pairKey)
      if (item.kind === 'storybook' && !group.story) group.story = item
      if (item.kind === 'game' && !group.game) group.game = item
    })
    const generated = [...groups.values()]
      .sort((a, b) => Number(b.pairKey) - Number(a.pairKey))
      .map(group => {
        const story = group.story
        if (!story) return null
        const pages = story.data?.pages || []
        const pairId = `${nodeId || chapter}_pair_${group.pairKey}`
        const pairedGame = group.game
          ? normalizeCard({
              id: group.game.resourceKey || `game_${pairId}`,
              resourceKey: group.game.resourceKey,
              resourceId: group.game.resourceId,
              quizId: group.game.quizId,
              sequence: group.game.sequence,
              pairIndex: group.game.pairIndex,
              nodeId,
              pairId,
              topic: chapter,
              subject: userStore.currentSubject,
              kind: 'game',
              title: chapter,
              data: group.game.data,
              completed: Boolean(group.game.completed),
              unlocked: group.game.unlocked !== false
            })
          : null
        return normalizeCard({
          id: story.resourceKey || `story_${pairId}`,
          resourceKey: story.resourceKey,
          resourceId: story.resourceId,
          sequence: story.sequence,
          pairIndex: story.pairIndex ?? group.pairKey,
          nodeId,
          pairId,
          topic: chapter,
          subject: userStore.currentSubject,
          kind: 'storybook',
          title: cleanUnitTitle(chapter, userStore.currentSubject),
          data: story.data,
          completed: Boolean(story.completed),
          unlocked: story.unlocked !== false,
          coverImage: pages?.[0]?.imageUrl || juniorState.value.chapterCard?.image || '',
          pairedGame
        })
      })
      .filter(Boolean)
    if (generated.length) {
      cards.value = orderStage1Cards(generated)
      focusCurrentStage1Unit()
      return
    }
  }
  // 小学低年级的资源必须由后台编排链生成，避免旧版前端 mock/智能体调用绕过画像、路径和资源规划。
  if (userStore.stage === 1) {
    cards.value = []
    return
  }
  const saved = loadSavedCards()
  if (!forceNext && saved?.cards?.length && saved.subject === userStore.currentSubject) {
    cards.value = orderStage1Cards(saved.cards.map(item => normalizeCard(item)))
    focusCurrentStage1Unit()
    return
  }

  const node = activeLearningNode()
  const chapterTopic = await pickTopicFromChapter()
  const topic = node?.knowledgePoint || node?.title || chapterTopic || userStore.currentSubject
  const base = {
    nodeId: node?.nodeId || '',
    topic,
    subject: userStore.currentSubject
  }

  const story = await buildStoryCard(base)
  const game = await buildGameCard(base)
  const oldCards = (saved?.cards?.length ? saved.cards : cards.value).map(item => normalizeCard(item))
  cards.value = orderStage1Cards(dedupeCards([story, game, ...oldCards]))
  focusCurrentStage1Unit()
  saveStage1State()
}

async function buildStoryCard(base) {
  let data = null
  try {
    data = await generateStorybook({
      userId: userStore.userId,
      stage: userStore.stage,
      subject: userStore.currentSubject,
      topic: base.topic
    })
  } catch {
    data = { title: `${base.topic}绘本`, pages: fallbackStoryPages(base.topic) }
  }
  return normalizeCard({
    ...base,
    id: `story_${base.nodeId || base.topic}`,
    pairId: base.nodeId || base.topic,
    kind: 'storybook',
    title: data?.title || `${base.topic}绘本`,
    data
  })
}

async function buildGameCard(base) {
  let data = null
  try {
    data = await generateQuiz({
      userId: userStore.userId,
      stage: userStore.stage,
      subject: userStore.currentSubject,
      topic: base.topic,
      count: 3
    })
  } catch {
    data = fallbackQuiz(base.topic)
  }
  return normalizeCard({
    ...base,
    id: `game_${base.nodeId || base.topic}`,
    pairId: base.nodeId || base.topic,
    kind: 'game',
    title: data?.title || `${base.topic}游戏`,
    data
  })
}

function normalizeCard(card) {
  const text = shortCoverText(card.topic, card.kind)
  const title = cleanUnitTitle(card.title || card.topic, text)
  return {
    ...card,
    title,
    titlePinyin: /[\u4e00-\u9fff]/.test(title) ? pinyin(title, { toneType: 'none' }) : '',
    coverText: text,
    coverChars: buildCoverChars(text),
    progressText: card.progressText || (card.kind === 'storybook' ? '点一点，听故事' : '点一点，玩闯关'),
    pairId: card.pairId || card.nodeId || card.topic,
    storyPageIndex: Number(card.storyPageIndex || 0),
    quizIndex: Number(card.quizIndex || 0),
    quizAnswers: Array.isArray(card.quizAnswers) ? card.quizAnswers : [],
    learningEvents: Array.isArray(card.learningEvents) ? card.learningEvents : [],
    attemptId: card.attemptId || Date.now(),
    completed: Boolean(card.completed),
    unlocked: card.unlocked !== false
  }
}

function cleanUnitTitle(title, fallback = '') {
  const value = String(title || fallback || '')
    .replace(/(?:\u7ed8\u672c|\u6d4b\u8bd5|\u5c0f\u6e38\u620f|\u95ef\u5173\u6311\u6218|\u7ec3\u4e60)/g, '')
    .replace(/[\s\-_：:|]+$/g, '')
    .trim()
  return value || String(fallback || '').trim()
}

function dedupeCards(source) {
  const seen = new Set()
  return source.filter(card => {
    const key = `${card.kind}_${card.nodeId || card.topic}_${card.title}`
    if (seen.has(key)) return false
    seen.add(key)
    return true
  })
}

function orderStage1Cards(source) {
  return [...source].sort((a, b) => {
    const ap = Number(a.pairIndex)
    const bp = Number(b.pairIndex)
    if (Number.isFinite(ap) && Number.isFinite(bp) && ap !== bp) return bp - ap
    return Number(b.sequence || 0) - Number(a.sequence || 0)
  })
}

function stage1PendingSequence(card) {
  const storySequence = Number(card?.sequence ?? Number(card?.pairIndex || 1) * 2 - 1)
  if (!card?.completed && card?.unlocked !== false) {
    return Number.isFinite(storySequence) ? storySequence : Number.MAX_SAFE_INTEGER
  }

  const game = card?.pairedGame
  const gameSequence = Number(game?.sequence ?? Number(card?.pairIndex || 1) * 2)
  if (card?.completed && game && !game.completed && game.unlocked !== false) {
    return Number.isFinite(gameSequence) ? gameSequence : Number.MAX_SAFE_INTEGER
  }
  return Number.POSITIVE_INFINITY
}

function focusCurrentStage1Unit() {
  if (!cards.value.length) {
    activeIndex.value = 0
    return
  }

  let currentIndex = -1
  let currentSequence = Number.POSITIVE_INFINITY
  cards.value.forEach((card, index) => {
    const sequence = stage1PendingSequence(card)
    if (sequence < currentSequence) {
      currentSequence = sequence
      currentIndex = index
    }
  })

  if (currentIndex < 0) {
    currentIndex = cards.value.findIndex(card => !card.completed || (card.pairedGame && !card.pairedGame.completed))
  }
  activeIndex.value = currentIndex >= 0 ? currentIndex : 0
}

function shortCoverText(topic, kind) {
  const clean = String(topic || '')
    .replace(/[《》“”"'，。！？、\s]/g, '')
  const content = clean.includes('人工智能') ? '人工智能' :
    clean.includes('信息科技') ? '信息科技' :
      clean.includes('语文') ? '语文' :
        clean.includes('数学') ? '数学' :
          clean.includes('英语') ? '英语' :
            clean.includes('科学') ? '科学' :
              clean.includes('艺术') ? '艺术' :
                clean.includes('体育') ? '体育' :
                  clean.includes('劳动') ? '劳动' : Array.from(clean || userStore.currentSubject).slice(0, 6).join('')
  const suffix = kind === 'storybook' ? '绘本' : '游戏'
  const base = content.includes(suffix) ? content : `${content}${suffix}`
  const text = Array.from(base).slice(0, 10).join('')
  if (hasFullPinyin(text)) return text
  return kind === 'storybook' ? '快乐绘本' : '快乐游戏'
}

const PINYIN_MAP = {
  人: 'ren', 工: 'gong', 智: 'zhi', 能: 'neng', 小: 'xiao', 伙: 'huo', 伴: 'ban',
  绘: 'hui', 本: 'ben', 游: 'you', 戏: 'xi', 信: 'xin', 息: 'xi', 科: 'ke', 技: 'ji',
  语: 'yu', 文: 'wen', 数: 'shu', 学: 'xue', 英: 'ying', 道: 'dao', 德: 'de',
  法: 'fa', 治: 'zhi', 艺: 'yi', 术: 'shu', 劳: 'lao', 动: 'dong', 体: 'ti',
  育: 'yu', 启: 'qi', 蒙: 'meng', 认: 'ren', 识: 'shi', 加: 'jia', 减: 'jian',
  乘: 'cheng', 除: 'chu', 拼: 'pin', 音: 'yin', 阅: 'yue', 读: 'du', 口: 'kou',
  算: 'suan', 图: 'tu', 形: 'xing', 颜: 'yan', 色: 'se', 故: 'gu', 事: 'shi',
  自: 'zi', 然: 'ran', 生: 'sheng', 活: 'huo', 课: 'ke', 堂: 'tang', 练: 'lian',
  习: 'xi', 资: 'zi', 源: 'yuan', 快: 'kuai', 乐: 'le', 与: 'yu'
}

function hasFullPinyin(text) {
  return Array.from(text).every(char => PINYIN_MAP[char] || /^[A-Za-z0-9]$/.test(char))
}

function buildCoverChars(text) {
  return Array.from(text).map((char, index) => ({
    char,
    index,
    pinyin: PINYIN_MAP[char] || char.toLowerCase()
  }))
}

function cleanOptionLabel(opt) {
  return String(opt || '')
    .replace(/^[A-D][.、．]\s*/i, '')
    .replace(/^[对错]\s*[.、．]\s*/, '')
    .trim()
    .slice(0, 8) || '选它'
}

function gameTextPinyin(text) {
  const value = String(text || '').trim()
  return /[\u4e00-\u9fff]/.test(value) ? pinyin(value, { toneType: 'none' }) : ''
}

function answerValueForOption(opt, index) {
  const answer = String(currentQuestion.value?.answer || '').trim()
  const letters = ['A', 'B', 'C', 'D']
  if (letters.includes(answer.toUpperCase())) return letters[index]
  if (answer === '对' || answer === '正确' || answer.toLowerCase() === 'true') {
    return index === 0 ? '对' : '错'
  }
  if (answer === '错' || answer === '错误' || answer.toLowerCase() === 'false') {
    return index === 0 ? '对' : '错'
  }
  return opt
}

function displayGameAnswer(question, answer) {
  const value = String(answer ?? '').trim()
  if (!value) return ''
  const optionIndex = ['A', 'B', 'C', 'D'].indexOf(value.toUpperCase())
  if (optionIndex >= 0 && question?.options?.[optionIndex] != null) {
    return cleanGameResultAnswer(question.options[optionIndex])
  }
  return cleanGameResultAnswer(value)
}

function cleanGameResultAnswer(answer) {
  return String(answer || '')
    .replace(/^[A-D][.、．]\s*/i, '')
    .replace(/^[对错]\s*[.、．]\s*/, '')
    .trim()
}

function normalizeGameAnswer(answer) {
  const value = String(answer ?? '').trim().toLowerCase()
  if (['对', '正确', 'true', 't', '√'].includes(value)) return 'true'
  if (['错', '错误', 'false', 'f', '×'].includes(value)) return 'false'
  return value
}

function optionIcon(opt, index) {
  const text = `${opt || ''}${learningCard.value?.topic || ''}${userStore.currentSubject || ''}`
  if (/语文|故事|文字|拼音|阅读|词/.test(text)) return ['📖', '📝', '🔤', '🎤'][index % 4]
  if (/数学|数字|加|减|乘|除|图形/.test(text)) return ['🔢', '🧩', '△', '⭐'][index % 4]
  if (/英语|单词|字母|abc/i.test(text)) return ['🔤', '🍎', '🐱', '🎧'][index % 4]
  if (/科学|植物|动物|太阳|水|空气/.test(text)) return ['🔬', '🌱', '☀️', '💧'][index % 4]
  if (/信息|人工智能|AI|机器|语音|图片|电脑/.test(text)) return ['🤖', '💻', '🎙️', '🖼️'][index % 4]
  return ['🌟', '🎈', '🧸', '🚀'][index % 4]
}

function speak(text) {
  if (!text) return
  speakWithTts(text, { interrupt: true, rate: 0.92, pitch: 1.1, volume: 1 })
}

// 小学首页的 AI 入口文案是固定内容，使用 profile-onboarding 持久音频缓存；
// 其它首页朗读仍走普通动态语音，避免动态内容占用固定缓存。
function speakKidsAiEntry(text) {
  if (!text) return
  speakWithTts(text, {
    interrupt: true,
    rate: 0.9,
    pitch: 1.08,
    volume: 1,
    scene: 'profile_onboarding'
  })
}

function stopStorybookAudio() {
  cancelTtsPlayback()
}

function readCurrentStoryPage() {
  stopStorybookAudio()
  speak(currentStoryText.value)
}

function closeLearningDialog() {
  stopStorybookAudio()
  learnVisible.value = false
}

function handleLearningDialogClosed() {
  stopStorybookAudio()
  saveStage1State()
}

function playVictorySound() {
  try {
    const AudioCtx = window.AudioContext || window.webkitAudioContext
    if (!AudioCtx) return
    const ctx = new AudioCtx()
    const notes = [523.25, 659.25, 783.99, 1046.5]
    notes.forEach((freq, index) => {
      const osc = ctx.createOscillator()
      const gain = ctx.createGain()
      osc.frequency.value = freq
      osc.type = 'sine'
      osc.connect(gain)
      gain.connect(ctx.destination)
      const start = ctx.currentTime + index * 0.13
      gain.gain.setValueAtTime(0.0001, start)
      gain.gain.exponentialRampToValueAtTime(0.22, start + 0.02)
      gain.gain.exponentialRampToValueAtTime(0.0001, start + 0.22)
      osc.start(start)
      osc.stop(start + 0.25)
    })
    setTimeout(() => ctx.close?.(), 900)
  } catch (e) { /* 音频播放失败不影响学习流程 */ }
}

function celebrate(message = '太棒啦，闯关成功！') {
  showConfetti.value = true
  showFireworks.value = true
  playVictorySound()
  speak(message)
  setTimeout(() => {
    showConfetti.value = false
    showFireworks.value = false
  }, 1800)
}

function celebrateStage2Quiz() {
  stage2QuizFireworks.value = true
  playStage2VictorySound()
  setTimeout(() => { stage2QuizFireworks.value = false }, 1800)
}

function fallbackStoryPages(topic) {
  return [
    { pageNo: 1, emoji: '🌞', text: `小朋友来到${topic}乐园，发现一个有趣的小问题。` },
    { pageNo: 2, emoji: '🧩', text: `我们一起看图、听一听，再用自己的话说一说。` },
    { pageNo: 3, emoji: '🌟', text: `太棒啦！你已经完成了${topic}的小故事。` }
  ]
}

function fallbackQuiz(topic) {
  return {
    quizId: '',
    title: `${topic}游戏练习`,
    questions: [
      { questionId: 'q1', type: 'choice', question: `下面哪个和${topic}最相关？`, options: [topic, '小汽车', '云朵'], answer: topic },
      { questionId: 'q2', type: 'judge', question: '学习时可以先听一听，再试一试。', answer: '对' }
    ]
  }
}

function loadSavedCards() {
  try {
    const data = JSON.parse(localStorage.getItem(storageKey.value) || 'null')
    return data
  } catch {
    return null
  }
}

function saveStage1State() {
  if (userStore.stage !== 1) return
  localStorage.setItem(storageKey.value, JSON.stringify({
    subject: userStore.currentSubject,
    activeIndex: activeIndex.value,
    cards: cards.value
  }))
}

function goNewerCard() {
  if (!cards.value.length || activeIndex.value <= 0) return
  activeIndex.value--
  saveStage1State()
}

function goOlderCard() {
  if (!cards.value.length || activeIndex.value >= cards.value.length - 1) return
  activeIndex.value++
  saveStage1State()
}

function openLearningCard(card) {
  if (card?.unlocked === false) {
    ElMessage.info('请先完成前面的学习资源。')
    return
  }
  cancelTtsPlayback()
  learningCard.value = card
  storyPageIndex.value = card.kind === 'storybook' ? 0 : Number(card.storyPageIndex || 0)
  if (card.kind === 'storybook') {
    card.storyPageIndex = 0
    storyImageRatio.value = '16 / 9'
  }
  quizIndex.value = Number(card.quizIndex || 0)
  currentAnswer.value = ''
  quizAnswers.value = card.quizAnswers || []
  storyDonePrompt.value = false
  gameFeedback.value = ''
  cardOpenedAt.value = Date.now()
  learnVisible.value = true
}

function prevStoryPage() {
  if (storyPageIndex.value <= 0) return
  stopStorybookAudio()
  storyPageIndex.value--
  storyImageRatio.value = '16 / 9'
  learningCard.value.storyPageIndex = storyPageIndex.value
  storyDonePrompt.value = false
  recordLearningEvent('storybook-page', { page: storyPageIndex.value + 1 })
  saveStage1State()
}

async function nextStoryPage() {
  if (storyPageIndex.value < storyPages.value.length - 1) {
    stopStorybookAudio()
    storyPageIndex.value++
    storyImageRatio.value = '16 / 9'
    learningCard.value.storyPageIndex = storyPageIndex.value
    recordLearningEvent('storybook-page', { page: storyPageIndex.value + 1 })
    saveStage1State()
    return
  }
  learningCard.value.completed = true
  learningCard.value.progressText = '绘本读完啦'
  learningCard.value.finishedAt = new Date().toISOString()
  storyDonePrompt.value = true
  recordLearningEvent('storybook-finished', {
    pageCount: storyPages.value.length,
    title: learningCard.value.title
  })
  reportCurrentStudySeconds('stage1_storybook')
  const updated = await markJuniorProgress({ userId: userStore.userId, stage: 1, subject: userStore.currentSubject, kind: 'storybook', resourceKey: learningCard.value.resourceKey }).catch(() => null)
  if (!updated) {
    ElMessage.warning('学习进度保存失败，请稍后再试。')
    return
  }
  const syncedStory = syncJuniorCards(updated)
  if (pairedGameAvailable(syncedStory)) {
    speak('故事读完啦！接下来玩一个小游戏，看看你记住了什么。')
    ElMessage.success('绘本读完啦，去玩一个小游戏吧！')
  } else {
    speak('故事读完啦！正在进行学习评估。')
    ElMessage.success('绘本读完啦，系统正在进行学习评估。')
    await loadJuniorState()
  }
  saveStage1State()
}

function openPairedGame(allowLocked = false) {
  stopStorybookAudio()
  const story = cards.value.find(card => card.pairId === learningCard.value?.pairId) || learningCard.value
  const game = story?.pairedGame
  if (!game || (!allowLocked && game.unlocked === false)) {
    ElMessage.warning('游戏还在准备中，请稍后再试')
    return
  }
  const idx = cards.value.indexOf(story)
  if (idx >= 0) activeIndex.value = idx
  openLearningCard(game)
  saveStage1State()
}

function pairedGameAvailable(card) {
  return Boolean(card?.pairedGame && card.pairedGame.unlocked !== false)
}

function pairedGameExists(card) {
  return Boolean(card?.pairedGame)
}

function syncJuniorCards(state) {
  juniorState.value = state
  const resourceMap = new Map((state?.resources || []).map(item => [item.resourceKey, item]))
  cards.value = cards.value.map(card => {
    const item = resourceMap.get(card.resourceKey)
    const pairedItem = card.pairedGame ? resourceMap.get(card.pairedGame.resourceKey) : null
    return {
      ...card,
      ...(item ? { completed: Boolean(item.completed), unlocked: item.unlocked !== false } : {}),
      ...(card.pairedGame && pairedItem
        ? { pairedGame: { ...card.pairedGame, completed: Boolean(pairedItem.completed), unlocked: pairedItem.unlocked !== false, data: pairedItem.data || card.pairedGame.data } }
        : {})
    }
  })
  if (learningCard.value?.kind === 'storybook') {
    const resourceKey = learningCard.value.resourceKey
    learningCard.value = cards.value.find(card => card.resourceKey === resourceKey) || learningCard.value
  }
  saveStage1State()
  return learningCard.value
}

function goDirectGameTest() {
  const game = learningCard.value?.pairedGame
  if (!game) return
  stopStorybookAudio()
  openPairedGame(true)
}

function chooseGameItem(item) {
  currentAnswer.value = item.value
  gameFeedback.value = `你选择了 ${item.icon}`
  recordLearningEvent('game-pick', {
    questionIndex: quizIndex.value + 1,
    question: currentQuestion.value?.question || '',
    answer: item.value,
    label: item.label
  })
  saveStage1State()
}

async function nextGameQuestion() {
  const q = currentQuestion.value
  quizAnswers.value.push({ questionId: q.questionId, answer: currentAnswer.value })
  learningCard.value.quizAnswers = quizAnswers.value
  currentAnswer.value = ''
  gameFeedback.value = ''
  recordLearningEvent('game-answer', {
    questionIndex: quizIndex.value + 1,
    questionId: q.questionId,
    answer: quizAnswers.value[quizAnswers.value.length - 1]?.answer
  })

  if (quizIndex.value < quizQuestions.value.length - 1) {
    quizIndex.value++
    learningCard.value.quizIndex = quizIndex.value
    saveStage1State()
    return
  }

  await finishGame()
}

async function finishGame() {
  try {
    const completedNodeId = learningCard.value?.nodeId
    let result
    if (learningCard.value?.data?.quizId) {
      result = await submitQuiz({
        quizId: learningCard.value.data.quizId,
        userId: userStore.userId,
        answers: quizAnswers.value
      })
    } else {
      result = buildStage1QuizResult()
    }
    learningCard.value.quizResult = result
    const passed = userStore.stage > 2 || quizPassesKidsRule(result)
    if (passed) {
      userStore.setPoints(userStore.points + (result?.gainedPoints || 0))
      await nextTick()
      celebrate(result?.encourage || '太棒啦，游戏闯关成功！')
    } else {
      showConfetti.value = false
      showFireworks.value = false
      ElMessage.info(kidsRetryMessage)
      speak(kidsRetryMessage)
    }

    // 低年级由后台编排器在资源全部完成后统一评估、更新画像并生成下一章节。
    if (passed && userStore.stage !== 1) {
      await refreshProfile({ userId: userStore.userId, subject: userStore.currentSubject })
      if (completedNodeId) {
        await updatePathProgress({ userId: userStore.userId, nodeId: completedNodeId, status: 'done' })
      }
    }
    let juniorUpdate = null
    if (passed && userStore.stage === 1) {
      juniorUpdate = await markJuniorProgress({
        userId: userStore.userId,
        stage: 1,
        subject: userStore.currentSubject,
        kind: 'game',
        resourceKey: learningCard.value.resourceKey
      }).catch(() => null)
      if (!juniorUpdate) throw new Error('低年级游戏进度保存失败')
    }
    if (passed) {
      learningCard.value.completed = true
      learningCard.value.progressText = '游戏完成啦'
      learningCard.value.finishedAt = new Date().toISOString()
    }
    recordLearningEvent('game-finished', {
      title: learningCard.value.title,
      result: learningCard.value.quizResult || null
    })
    reportCurrentStudySeconds('stage1_game')
    if (!passed) {
      saveStage1State()
      return
    }
    ElMessage.success('游戏完成啦，AI 已更新学习画像！')

    if (userStore.stage === 1) {
      syncJuniorCards(juniorUpdate)
      if (juniorUpdate.workflowStage !== 'READY') {
        await loadJuniorState()
      } else {
        const nextIndex = cards.value.findIndex(card => !card.completed && card.unlocked)
        if (nextIndex >= 0) activeIndex.value = nextIndex
        saveStage1State()
      }
      return
    }

    if (userStore.stage !== 1) {
      await activateNextNode(completedNodeId)
      const latest = await getCurrentPath(userStore.userId, userStore.currentSubject, userStore.stage)
      if (latest) path.value = latest
      await prepareStage1Cards(true)
    }
  } catch (error) {
    if (learningCard.value?.quizResult) {
      ElMessage.warning('答题结果已展示，但学习进度保存失败，请稍后再试。')
    } else {
      ElMessage.error(error?.message || '练习提交失败，请稍后再试。')
    }
  }
}

function buildStage1QuizResult() {
  const results = quizQuestions.value.map((question, index) => {
    const submitted = quizAnswers.value.find(item => String(item.questionId) === String(question.questionId))
      || quizAnswers.value[index]
      || {}
    const correct = normalizeGameAnswer(submitted.answer) === normalizeGameAnswer(question.answer)
    return {
      questionId: question.questionId,
      correct,
      rightAnswer: question.answer,
      explain: question.explain || (correct ? '回答正确，真棒！' : '看看正确答案，再想一想。')
    }
  })
  const correctCount = results.filter(item => item.correct).length
  return {
    score: correctCount,
    total: results.length,
    gainedPoints: correctCount,
    results,
    encourage: correctCount === results.length
      ? '太棒啦！全部答对了！'
      : `你答对了 ${correctCount} 道题，看看解析再试一次吧！`
  }
}

function isLastLearningNode(nodeId) {
  if (!nodeId || !nodes.value.length) return false
  return !nodes.value.some(node => node.nodeId !== nodeId && node.status !== 'done')
}

async function activateNextNode(doneNodeId) {
  const next = nodes.value
    .filter(node => node.nodeId !== doneNodeId && node.status !== 'done')
    .sort((a, b) => (a.seq || 0) - (b.seq || 0))[0]
  if (next?.nodeId && next.status !== 'doing') {
    await updatePathProgress({ userId: userStore.userId, nodeId: next.nodeId, status: 'doing' }).catch(() => {})
  }
}

async function finishCurrentPathAndStartNext() {
  ElMessage.success('本轮学习完成，AI 正在评估并准备新的学习路径')
  await runEvaluation({ userId: userStore.userId, subject: userStore.currentSubject }).catch(() => null)
  await refreshProfile({ userId: userStore.userId, subject: userStore.currentSubject }).catch(() => null)
  const nextPath = await generatePath({
    userId: userStore.userId,
    stage: userStore.stage,
    subject: userStore.currentSubject,
    goal: `${userStore.currentSubject}下一轮快乐学习`
  })
  path.value = nextPath
  await prepareStage1Cards(true)
}

function restartLearning() {
  restartingAttempt.value = Date.now()
  const pairId = learningCard.value?.pairId
  const storyIndex = cards.value.findIndex(card => card.pairId === pairId)
  const story = storyIndex >= 0 ? cards.value[storyIndex] : cards.value[activeIndex.value]
  if (!story) return
  story.storyPageIndex = 0
  story.quizIndex = 0
  story.quizAnswers = []
  story.attemptId = restartingAttempt.value
  activeIndex.value = storyIndex >= 0 ? storyIndex : activeIndex.value
  recordLearningEvent('restart', { attemptId: restartingAttempt.value })
  saveStage1State()
  openLearningCard(story)
}

function recordLearningEvent(type, detail = {}) {
  if (!learningCard.value) return
  const event = {
    type,
    detail,
    cardId: learningCard.value.id,
    title: learningCard.value.title,
    kind: learningCard.value.kind,
    topic: learningCard.value.topic,
    nodeId: learningCard.value.nodeId,
    attemptId: learningCard.value.attemptId,
    at: new Date().toISOString()
  }
  learningCard.value.learningEvents = [...(learningCard.value.learningEvents || []), event]
  try {
    const old = JSON.parse(localStorage.getItem(recordStorageKey.value) || '[]')
    old.unshift(event)
    localStorage.setItem(recordStorageKey.value, JSON.stringify(old.slice(0, 300)))
  } catch {
    localStorage.setItem(recordStorageKey.value, JSON.stringify([event]))
  }
}

function reportCurrentStudySeconds(module) {
  const seconds = Math.max(6, Math.round((Date.now() - (cardOpenedAt.value || Date.now())) / 1000))
  recordStudy({ userId: userStore.userId, module, subject: userStore.currentSubject, seconds }).catch(() => {})
  cardOpenedAt.value = Date.now()
}

async function openStage1Chat() {
  stage1ChatSession += 1
  if (!stage1Messages.value.length) {
    const welcomeMessage = {
      role: 'assistant',
      content: `你好呀，我是你的${userStore.currentSubject}AI小助手。你可以点麦克风和我说话，也可以打字问我。`
    }
    stage1Messages.value = [welcomeMessage]
    speakKidsAiEntry(welcomeMessage.content)
  }
  stage1ChatVisible.value = true
  await scrollKidChatBottom()
}

async function openStage2Chat() {
  cancelTtsPlayback()
  stage1ChatSession += 1
  if (!stage1Messages.value.length) {
    stage1Messages.value = [{
      role: 'assistant',
      content: `你好，我是你的${userStore.currentSubject}AI功课辅导助手。你可以问作业里的知识点、解题步骤，也可以让我帮你复习刚学的内容。`
    }]
  }
  stage1ChatVisible.value = true
  await scrollKidChatBottom()
}

function stopStage1ChatPlayback() {
  stage1ChatSession += 1
  cancelTtsPlayback()
  if (stage1Recognition) {
    try { stage1Recognition.abort?.() } catch { /* 关闭对话框时忽略识别器异常。 */ }
    stage1Recognition = null
  }
  stage1Listening.value = false
}

function closeStage1Chat() {
  stage1ChatVisible.value = false
  stopStage1ChatPlayback()
}

function handleStage1ChatClosed() {
  stopStage1ChatPlayback()
}

async function ensureStage1Conversation() {
  if (stage1ConversationId.value) return stage1ConversationId.value
  const data = await createConversation({
    userId: userStore.userId,
    title: `${userStore.stage === 2 ? '小学高年级功课辅导' : '小学低年级AI对话'}-${new Date().toLocaleDateString()}`
  })
  stage1ConversationId.value = data.conversationId
  return stage1ConversationId.value
}

async function scrollKidChatBottom() {
  await nextTick()
  if (kidChatBoxRef.value) kidChatBoxRef.value.scrollTop = kidChatBoxRef.value.scrollHeight
}

async function sendStage1Chat(text, inputType = 'text') {
  const content = String(text != null ? text : stage1Input.value).trim()
  if (!content || stage1Sending.value) return
  const chatSession = stage1ChatSession
  stage1Input.value = ''
  stage1Messages.value.push({ role: 'user', content })
  stage1Sending.value = true
  await scrollKidChatBottom()
  let assistantMessage = null
  try {
    const cid = await ensureStage1Conversation()
    const data = await sendMessageStream({
      userId: userStore.userId,
      conversationId: cid,
      content,
      inputType,
      subject: userStore.currentSubject
    }, {
      onDelta(chunk) {
        if (!assistantMessage) {
          assistantMessage = { role: 'assistant', content: '' }
          stage1Messages.value.push(assistantMessage)
          stage1StreamingReply.value = true
        }
        assistantMessage.content += chunk
        scrollKidChatBottom()
      }
    })
    const reply = normalizeChatReply(data?.reply, assistantMessage?.content)
    if (!assistantMessage) stage1Messages.value.push({ role: 'assistant', content: reply })
    else assistantMessage.content = reply
    if (stage1ChatVisible.value && chatSession === stage1ChatSession) speak(reply)
  } catch {
    if (assistantMessage) assistantMessage.content = CHAT_UNAVAILABLE_REPLY
    else stage1Messages.value.push({ role: 'assistant', content: CHAT_UNAVAILABLE_REPLY })
    if (stage1ChatVisible.value && chatSession === stage1ChatSession) speakKidsAiEntry(CHAT_UNAVAILABLE_REPLY)
  } finally {
    stage1Sending.value = false
    stage1StreamingReply.value = false
    scrollKidChatBottom()
  }
}

function startStage1Voice() {
  if (stage1Listening.value && stage1Recognition) {
    stage1Recognition.stop()
    return
  }
  const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
  if (!SpeechRecognition) {
    speakKidsAiEntry('这个浏览器暂时不能语音识别，你可以打字问我。')
    ElMessage.warning('当前浏览器不支持语音识别，请打字提问')
    stage1Input.value = stage1Input.value || '我想问：'
    return
  }
  const recognition = new SpeechRecognition()
  stage1Recognition = recognition
  recognition.lang = 'zh-CN'
  recognition.interimResults = false
  recognition.maxAlternatives = 1
  recognition.continuous = false
  recognition.onstart = () => {
    stage1Listening.value = true
    ElMessage.info('正在听，请开始说话')
  }
  recognition.onresult = async (event) => {
    const rawText = event.results?.[0]?.[0]?.transcript || ''
    if (!rawText) return
    try {
      const data = await cleanVoice({ userId: userStore.userId, rawText })
      sendStage1Chat(data.cleanText || rawText, 'voice')
    } catch {
      sendStage1Chat(rawText, 'voice')
    }
  }
  recognition.onerror = () => {
    stage1Listening.value = false
    speakKidsAiEntry('没有听清楚，再试一次吧。')
    ElMessage.warning('没有听清楚，请再点一次麦克风')
  }
  recognition.onend = () => {
    stage1Listening.value = false
    stage1Recognition = null
  }
  try {
    recognition.start()
  } catch {
    stage1Listening.value = false
    stage1Recognition = null
    ElMessage.warning('语音功能启动失败，请检查浏览器麦克风权限')
  }
}

watch(stage2CarouselCards, cards => {
  if (!cards.length) {
    stage2CarouselIndex.value = 0
    return
  }
  if (stage2CarouselIndex.value > cards.length - 1) stage2CarouselIndex.value = cards.length - 1
}, { immediate: true })

watch(() => userStore.currentSubject, () => {
  stage2PathCards.value = []
  stage2CarouselIndex.value = 0
  loadStage2PathCards()
  loadPath()
})

function handleJuniorWorkflowState(event) {
  const detail = event?.detail || {}
  if (![1, 2].includes(userStore.stage) || String(detail.userId) !== String(userStore.userId)) return
  if (detail.subject && detail.subject !== userStore.currentSubject) return
  loadPath()
}

function openNode(node) {
  curNode.value = node
  dlgVisible.value = true
}

function startLearn(type) {
  const topic = curNode.value?.knowledgePoint || curNode.value?.title || userStore.currentSubject
  dlgVisible.value = false
  if (curNode.value && curNode.value.status === 'pending') {
    updatePathProgress({ userId: userStore.userId, nodeId: curNode.value.nodeId, status: 'doing' })
      .then(() => { curNode.value.status = 'doing' }).catch(() => {})
  }
  const routeMap = { storybook: '/storybook', video: '/resources', quiz: '/quiz' }
  router.push({ path: routeMap[type], query: { topic, auto: 1 } })
}

async function markDone() {
  try {
    await updatePathProgress({ userId: userStore.userId, nodeId: curNode.value.nodeId, status: 'done' })
    curNode.value.status = 'done'
    ElMessage.success('🎉 太棒了! 关卡完成!')
    dlgVisible.value = false
  } catch (e) { /* 拦截器已提示 */ }
}

function goVoiceChat() {
  router.push({ path: '/chat', query: { voice: 1 } })
}

onMounted(() => {
  window.addEventListener('junior-workflow-state', handleJuniorWorkflowState)
  window.addEventListener('message', handleStage2BilibiliMessage)
  loadPath()
})

onBeforeUnmount(() => {
  stopStorybookAudio()
  stage2VideoRef.value?.pause?.()
  if (stage1Recognition) {
    try { stage1Recognition.abort?.() } catch { /* 页面卸载时忽略识别器异常。 */ }
    stage1Recognition = null
  }
  window.removeEventListener('junior-workflow-state', handleJuniorWorkflowState)
  window.removeEventListener('message', handleStage2BilibiliMessage)
  if (juniorStatePoll) clearInterval(juniorStatePoll)
})
</script>

<style scoped lang="scss">
.home-kids {
  min-height: 100vh;
  padding: 70px 20px 140px;
  position: relative;
  overflow: hidden;
  box-sizing: border-box;
}
.home-kids.hk-stage1 {
  height: calc(100vh - 70px);
  min-height: 0;
  padding: 0 18px 70px;
}
.home-kids.hk-stage2 {
  height: calc(100vh - 74px);
  min-height: 0;
  padding: 0 18px 58px;
  overflow: hidden;
}
.deco { position: absolute; font-size: 44px; opacity: 0.85; pointer-events: none; }
.map-title { text-align: center; font-size: var(--font-title); margin: 0 0 4px; }
.map-goal { text-align: center; color: var(--text-sub); font-weight: 700; margin: 0 0 18px; }
.hk-stage2 .map-title {
  max-width: min(820px, 92vw);
  min-height: 0;
  margin: 0 auto;
  padding: 10px 0;
  color: #265f73;
  font-size: 24px;
  line-height: 1.18;
  font-weight: 900;
}

.stage1-carousel-wrap {
  position: relative;
  max-width: 1240px;
  height: calc(100vh - 150px);
  min-height: 430px;
  max-height: 590px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: 150px minmax(500px, 720px) 150px;
  align-items: center;
  justify-content: center;
  gap: 4px;
}

.film-board {
  position: relative;
  width: min(720px, 55vw, calc((100vh - 170px) * 1.333));
  aspect-ratio: 4 / 3;
  filter: drop-shadow(0 16px 26px rgba(255, 140, 26, .18));
}

.film-overlay {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: contain;
  z-index: 2;
  pointer-events: none;
}

.film-window {
  position: absolute;
  left: 14.0%;
  right: 12.0%;
  top: 24.8%;
  bottom: 21.2%;
  overflow: hidden;
  border-radius: 20px;
  z-index: 1;
  background: rgba(255, 255, 255, .62);
}

.card-track {
  width: 100%;
  height: 100%;
  display: flex;
  transition: transform .52s cubic-bezier(.22, .72, .26, 1);
  will-change: transform;
}

.gcompris-card {
  flex: 0 0 100%;
  width: 100%;
  height: 100%;
  border: 0;
  border-radius: 0;
  background: #fff8df;
  box-shadow: none;
  padding: 0;
  cursor: pointer;
  display: grid;
  grid-template-rows: 52% 48%;
  overflow: hidden;
  transition: filter .18s ease;
}
.gcompris-card.with-image-cover {
  display: block;
}
.gcompris-card:hover {
  filter: brightness(1.03) saturate(1.04);
}
.gcompris-card.locked {
  filter: grayscale(.16) saturate(.72);
  opacity: .62;
  cursor: not-allowed;
}
.gcompris-card.locked:hover { filter: grayscale(.16) saturate(.72); }

.cover-scene {
  position: relative;
  height: 100%;
  border-radius: 0;
  overflow: hidden;
  background:
    radial-gradient(circle at 20% 22%, rgba(255,255,255,.95) 0 10%, transparent 11%),
    linear-gradient(180deg, #87dfff 0%, #bff3ff 48%, #8de17d 49%, #65c85d 100%);
}
.gcompris-card.with-image-cover .cover-scene {
  height: 100%;
}
.image-cover-scene {
  background: #fff4da;
}
.chapter-card-image {
  position: absolute;
  inset: 0;
  z-index: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  opacity: .98;
}
.cover-image-caption {
  position: absolute;
  inset: auto 0 0;
  z-index: 2;
  min-height: 31%;
  padding: 17px 28px 15px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  gap: 5px;
  text-align: center;
  color: #fff;
  background: linear-gradient(180deg, transparent 0%, rgba(45, 34, 28, .1) 8%, rgba(45, 34, 28, .6) 100%);
  text-shadow: 0 2px 5px rgba(50, 28, 20, .7);
}
.cover-image-caption strong {
  max-width: 100%;
  font-size: clamp(18px, 2.05vw, 30px);
  line-height: 1.2;
  font-weight: 900;
  overflow-wrap: anywhere;
}
.cover-image-caption span {
  max-width: 100%;
  font-size: clamp(12px, 1.3vw, 18px);
  line-height: 1.25;
  font-weight: 800;
  overflow-wrap: anywhere;
}
.cover-scene > :not(.chapter-card-image) { z-index: 1; }
.cover-scene > .cover-image-caption { z-index: 2; }
.gcompris-card.game .cover-scene {
  background:
    radial-gradient(circle at 80% 18%, rgba(255,255,255,.95) 0 9%, transparent 10%),
    linear-gradient(180deg, #8ed6ff 0%, #d7f8ff 52%, #ffd56c 53%, #ffa84f 100%);
}
.cover-sun, .cover-cloud, .cover-main, .cover-helper, .cover-tree {
  position: absolute;
  line-height: 1;
}
.cover-sun { right: 24px; top: 14px; font-size: 34px; }
.cover-cloud { font-size: 30px; opacity: .9; }
.cover-cloud.c1 { left: 22px; top: 18px; }
.cover-cloud.c2 { left: 104px; top: 44px; transform: scale(.72); }
.cover-main { left: 50%; top: 41%; transform: translate(-50%, -50%); font-size: 64px; }
.cover-helper { right: 86px; bottom: 26px; font-size: 34px; }
.cover-tree { left: 46px; bottom: 24px; font-size: 36px; }
.cover-label {
  position: absolute;
  left: 50%;
  bottom: 8px;
  transform: translateX(-50%);
  min-width: 180px;
  max-width: 88%;
  padding: 8px 16px 8px;
  border-radius: 30px;
  color: #714319;
  background: rgba(255, 255, 255, .92);
  border: 4px solid rgba(255, 205, 94, .86);
  text-align: center;
  display: flex;
  justify-content: center;
  flex-wrap: wrap;
  gap: 2px;
}

.cover-char {
  display: inline-flex;
  flex-direction: column;
  align-items: center;
  min-width: 28px;
}

.cover-pinyin {
  min-height: 14px;
  font-size: 12px;
  line-height: 1;
  color: #8a6a2e;
  font-weight: 800;
}

.cover-hanzi {
  font-size: 24px;
  line-height: 1.05;
  font-weight: 900;
}

.resource-info {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 5px;
  padding: 10px 18px 14px;
  text-align: center;
  color: #68431e;
}
.resource-type {
  align-self: center;
  border-radius: 999px;
  background: #ffec9a;
  color: #985b10;
  padding: 4px 12px;
  font-weight: 900;
  font-size: 13px;
}
.resource-info strong {
  font-size: 20px;
  color: #4f351e;
  line-height: 1.25;
}
.resource-info small {
  color: #8f7048;
  font-size: 14px;
  font-weight: 800;
}

.nav-animal {
  border: 0;
  background: transparent;
  cursor: pointer;
  padding: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: transform .18s ease;
}
.nav-animal:hover { transform: scale(1.05); }
.nav-animal:disabled {
  cursor: default;
  opacity: .38;
  filter: grayscale(.15);
}
.nav-animal:disabled:hover { transform: none; }
.nav-animal img {
  width: min(142px, 11vw, 23vh);
  height: auto;
  display: block;
  filter: drop-shadow(0 10px 16px rgba(120, 80, 30, .12));
}
.nav-prev { justify-self: end; }
.nav-next { justify-self: start; }

.mini-deco {
  position: absolute;
  z-index: 1;
  width: auto;
  height: min(95px, 8vw, 15vh);
  object-fit: contain;
  filter: drop-shadow(0 8px 10px rgba(120, 80, 30, .13));
  pointer-events: none;
}
.d1 { left: 1.8%; top: 18%; }
.d2 {
  left: calc(12% - 100px);
  bottom: 2%;
  height: min(143px, 12vw, 22.5vh);
}
.d3 { right: 5%; top: 16%; }
.d4 { right: 12.5%; bottom: 1%; }

.stage2-main {
  width: min(1320px, 98vw);
  height: calc(100% - 50px);
  margin: 0 auto;
  display: grid;
  grid-template-columns: minmax(115px, 165px) minmax(0, 1fr);
  align-items: center;
  gap: clamp(8px, 1vw, 14px);
}

.stage2-unit-carousel {
  height: min(calc(100vh - 150px), 520px);
  min-height: 405px;
  display: grid;
  grid-template-rows: 114px minmax(165px, 1fr) 123px;
  align-items: center;
  justify-items: center;
  pointer-events: auto;
}

.stage2-carousel-nav {
  width: min(225px, 16.5vw);
  height: 114px;
  border: 0;
  padding: 0;
  background: transparent;
  cursor: pointer;
  transition: transform .18s ease, opacity .18s ease;
  filter: drop-shadow(0 8px 12px rgba(47, 140, 176, .14));
}

.stage2-carousel-nav:hover {
  transform: translateY(-2px) scale(1.04);
}

.stage2-carousel-nav:disabled {
  cursor: default;
  opacity: .36;
  filter: grayscale(.18);
}

.stage2-carousel-nav:disabled:hover {
  transform: none;
}

.stage2-carousel-nav img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}

.stage2-car-window {
  position: relative;
  width: 100%;
  aspect-ratio: 1993 / 1513;
  max-height: calc((100vh - 310px) / 2);
  min-height: 165px;
  filter: drop-shadow(0 8px 12px rgba(32, 110, 148, .16));
}

.stage2-car-panel {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
  border-radius: 26px;
}

.stage2-windshield {
  position: absolute;
  left: 13.8%;
  top: 14.2%;
  width: 72.2%;
  height: 67.8%;
  overflow: hidden;
  border-radius: 8% 8% 3% 3% / 8% 8% 4% 4%;
  background: rgba(207, 239, 255, .78);
  z-index: 2;
  clip-path: polygon(3% 0, 97% 0, 100% 9%, 100% 92%, 96% 100%, 4% 100%, 0 92%, 0 9%);
}

.stage2-card-track {
  height: 100%;
  transition: transform .56s cubic-bezier(.22, .72, .26, 1);
  will-change: transform;
}

.stage2-resource-card {
  position: relative;
  width: 100%;
  height: 100%;
  display: block;
  border: 0;
  padding: 0;
  cursor: pointer;
  background: transparent;
  overflow: hidden;
}

.stage2-card-cover {
  position: relative;
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  align-content: center;
  grid-template-rows: auto auto auto;
  gap: clamp(3px, .7vw, 8px);
  padding: clamp(6px, .8vw, 12px);
  box-sizing: border-box;
  overflow: hidden;
  background:
    radial-gradient(circle at 18% 18%, rgba(255,255,255,.95) 0 8%, transparent 9%),
    radial-gradient(circle at 80% 16%, rgba(255,255,255,.72) 0 7%, transparent 8%),
    linear-gradient(180deg, #8ce4ff 0%, #c7f5ff 48%, #8ada74 49%, #5fc86b 100%);
  color: #25416d;
}

.stage2-resource-card.animation-card .stage2-card-cover {
  background:
    radial-gradient(circle at 76% 18%, rgba(255,255,255,.9) 0 9%, transparent 10%),
    linear-gradient(180deg, #8fdcff 0%, #d9f7ff 48%, #ffd86d 49%, #ffb45d 100%);
}

.stage2-resource-card.practice-card .stage2-card-cover {
  background:
    radial-gradient(circle at 20% 20%, rgba(255,255,255,.92) 0 8%, transparent 9%),
    linear-gradient(180deg, #b0e7ff 0%, #effbff 45%, #b7e675 46%, #72c95f 100%);
}

.stage2-card-cover::before,
.stage2-card-cover::after {
  content: '';
  position: absolute;
  pointer-events: none;
}

.stage2-card-cover::before {
  left: -8%;
  right: -8%;
  bottom: 0;
  height: 20%;
  background:
    repeating-linear-gradient(90deg, rgba(255,255,255,.78) 0 12px, transparent 12px 24px),
    linear-gradient(180deg, rgba(88, 151, 170, .18), rgba(56, 120, 140, .28));
  transform: skewY(-5deg);
}

.stage2-card-cover::after {
  left: 12%;
  right: 12%;
  bottom: 22%;
  height: 4px;
  border-radius: 999px;
  background: rgba(255,255,255,.78);
  box-shadow: 0 10px 0 rgba(255,255,255,.58);
  transform: rotate(-4deg);
}

.stage2-card-badge {
  position: absolute;
  left: clamp(5px, .7vw, 10px);
  top: clamp(5px, .7vw, 10px);
  z-index: 1;
  border-radius: 999px;
  padding: 3px 8px;
  background: rgba(255, 241, 133, .95);
  color: #8b5a04;
  font-size: clamp(10px, .9vw, 12px);
  font-weight: 900;
  box-shadow: 0 3px 0 rgba(153, 111, 30, .18);
}

.stage2-card-icon {
  position: relative;
  z-index: 1;
  width: clamp(34px, 5vw, 58px);
  height: clamp(34px, 5vw, 58px);
  border-radius: clamp(12px, 1.6vw, 18px);
  display: grid;
  place-items: center;
  background: rgba(255, 255, 255, .9);
  color: #2d79bb;
  font-size: clamp(20px, 3.4vw, 34px);
  font-weight: 900;
  box-shadow: 0 9px 0 rgba(39, 124, 165, .16);
}

.stage2-card-cover strong {
  position: relative;
  z-index: 1;
  max-width: 92%;
  padding: 5px 9px;
  border-radius: 999px;
  background: rgba(255, 255, 255, .92);
  color: #274c6f;
  font-size: clamp(11px, 1.1vw, 15px);
  line-height: 1.15;
  font-weight: 900;
  text-align: center;
  white-space: normal;
  word-break: keep-all;
  box-shadow: 0 5px 0 rgba(54, 118, 154, .12);
}

.stage2-resource-card:hover .stage2-card-cover {
  filter: brightness(1.04) saturate(1.05);
}

.stage2-resource-card.selected .stage2-card-cover {
  outline: 5px solid rgba(255, 235, 91, .95);
  outline-offset: -8px;
}

.stage2-road-wrap {
  position: relative;
  width: 100%;
  height: 100%;
  margin: 0 auto;
  overflow: hidden;
}
.stage2-chapter-card-image {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  opacity: .92;
}
.stage2-resource-card:has(.stage2-chapter-card-image) .stage2-card-badge,
.stage2-resource-card:has(.stage2-chapter-card-image) .stage2-card-icon {
  display: none;
}
.stage2-resource-card:has(.stage2-chapter-card-image) .stage2-card-cover strong {
  position: relative;
  z-index: 2;
  padding: 8px 12px;
  color: #174f78;
  background: rgba(255, 255, 255, .86);
  border-radius: 12px;
  text-shadow: none;
}

.stage2-road-board {
  position: relative;
  width: min(788.48px, 67.584vw);
  height: min(calc(100vh - 142px), 578px);
  max-height: calc(100vh - 142px);
  min-height: 0;
  margin: 0 auto;
  transform: translateX(-70px);
  border-radius: 28px;
  overflow: hidden;
  background:
    linear-gradient(90deg, rgba(236, 255, 250, .55), rgba(255, 251, 228, .12) 8%, rgba(255, 251, 228, .12) 92%, rgba(236, 255, 250, .55)),
    url('@/assets/images/stage2-road-map.png') center / 100% 100% no-repeat;
  box-shadow: 0 16px 32px rgba(35, 140, 166, .16);
}

.stage2-road-board::after {
  content: '';
  position: absolute;
  inset: 0;
  pointer-events: none;
  box-shadow: inset 0 0 48px rgba(238, 255, 249, .72);
}

.road-step {
  position: absolute;
  z-index: 3;
  transform: translate(-50%, -50%);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.road-step-label {
  position: absolute;
  bottom: calc(100% + 7px);
  left: 50%;
  transform: translateX(-50%);
  max-width: 148px;
  min-width: 86px;
  padding: 5px 12px;
  border-radius: 999px;
  background: rgba(255, 247, 204, .94);
  color: #8b4a12;
  border: 2px solid rgba(255, 172, 66, .88);
  box-shadow: 0 4px 0 rgba(181, 100, 30, .18);
  font-size: 13px;
  line-height: 1.15;
  font-weight: 900;
  text-align: center;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.road-step-btn {
  position: relative;
  width: clamp(34px, 4.5vw, 54px);
  height: clamp(34px, 4.5vw, 54px);
  border: 4px solid #fff;
  border-radius: 50%;
  cursor: pointer;
  background: linear-gradient(180deg, #ff7272 0%, #dc1e29 100%);
  color: #fff;
  box-shadow:
    0 8px 0 rgba(92, 44, 38, .36),
    0 10px 18px rgba(80, 40, 30, .24);
  font-size: clamp(15px, 1.8vw, 22px);
  font-weight: 900;
  transition: transform .16s ease, filter .16s ease;
}

.road-step-btn:hover {
  transform: translateY(-3px) scale(1.06);
  filter: brightness(1.05);
}

.road-step.done .road-step-btn {
  background: linear-gradient(180deg, #7fe28b 0%, #20aa45 100%);
}

.road-step.selected .road-step-btn {
  box-shadow:
    0 0 0 8px rgba(255, 235, 91, .78),
    0 8px 0 rgba(92, 44, 38, .28),
    0 10px 18px rgba(80, 40, 30, .18);
}

.road-step.active .road-step-btn::before {
  content: '';
  position: absolute;
  inset: -13px;
  border-radius: 50%;
  border: 4px solid rgba(255, 245, 132, .9);
  box-shadow: 0 0 20px rgba(255, 236, 74, .95);
  animation: stage2-pulse 1.35s ease-in-out infinite;
}

.road-step.locked .road-step-btn {
  background: linear-gradient(180deg, #ff6969 0%, #c71925 100%);
}

.stage2-car {
  position: absolute;
  z-index: 5;
  transform: translate(44%, -50%) scaleX(-1);
  font-size: clamp(30px, 4.4vw, 54px);
  filter: drop-shadow(0 7px 8px rgba(65, 52, 30, .24));
  animation: stage2-car-float 1.45s ease-in-out infinite;
  pointer-events: none;
}

.stage2-confetti {
  position: absolute;
  inset: 0;
  z-index: 20;
  pointer-events: none;
  overflow: hidden;
}

.stage2-confetti span {
  position: absolute;
  left: calc(var(--x) * 1%);
  top: -30px;
  font-size: 26px;
  animation: stage2-confetti-fall 1.65s ease-out forwards;
  animation-delay: calc(var(--d) * .055s);
}

.stage2-ai-entry {
  position: fixed;
  right: 10px;
  bottom: 0;
  z-index: 520;
  width: min(260px, 14vw);
  min-width: 220px;
  height: min(470px, 43vh);
  min-height: 360px;
  display: flex;
  justify-content: center;
  align-items: flex-end;
  pointer-events: none;
}

:global(body.junior-guide-open .stage2-ai-entry) {
  visibility: hidden;
  pointer-events: none;
}

.stage2-ai-bubble {
  position: absolute;
  left: 44%;
  bottom: calc(100% + 14px);
  transform: translateX(-50%);
  width: 176px;
  max-width: 176px;
  padding: 10px 14px;
  border-radius: 18px 18px 18px 4px;
  background: rgba(255, 255, 255, .9);
  color: #24667d;
  box-shadow: 0 8px 18px rgba(47, 140, 176, .16);
  font-size: 14px;
  line-height: 1.45;
  font-weight: 900;
  pointer-events: auto;
}

.stage2-ai-btn {
  width: 100%;
  height: 100%;
  border: 0;
  padding: 0;
  background: transparent;
  cursor: pointer;
  filter: drop-shadow(0 10px 16px rgba(40, 112, 144, .18));
  animation: stage2-ai-float 1.9s ease-in-out infinite;
  pointer-events: auto;
}

.stage2-ai-btn img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  object-position: center bottom;
  display: block;
}

.stage2-ai-btn:hover {
  transform: scale(1.04);
}

:deep(.stage2-blue-dialog .el-dialog) {
  border-radius: 28px;
  background: transparent;
  box-shadow: 0 22px 44px rgba(41, 126, 190, .22);
}

.stage2-shell {
  border-color: #bfe3ff;
  background: #d9f0ff;
  color: #1f5f84;
}

.stage2-shell .learn-top h2 {
  color: #1f5f84;
}

.stage2-shell .close-learn {
  color: #e60000;
}

.stage2-blue-dialog .kid-chat-box {
  border-color: rgba(255,255,255,.86);
  background: #d9f0ff;
}

.stage2-blue-dialog .kid-chat-input {
  background: rgba(224, 244, 255, .78);
}

.stage2-blue-dialog .kid-bubble {
  color: #1f5f84;
  background: rgba(255,255,255,.9);
}

.stage2-blue-dialog .kid-msg.user .kid-bubble,
.stage2-blue-dialog .kid-send-btn,
.stage2-blue-dialog .kid-voice-btn {
  background: #4da7e8;
}

.stage2-media-box {
  height: calc(min(680px, 86vh) - 104px);
  border: 6px solid rgba(255,255,255,.86);
  border-radius: 26px;
  background: #d9f0ff;
  padding: 20px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  overflow: hidden;
}

.stage2-video,
.stage2-bilibili-player {
  width: min(900px, 100%);
  height: min(440px, 58vh);
  border-radius: 22px;
  background: #14384f;
  box-shadow: 0 12px 24px rgba(31, 95, 132, .18);
}

.stage2-video-stage {
  position: relative;
  width: min(900px, 100%);
  height: min(440px, 58vh);
  border-radius: 22px;
  background: #14384f;
  box-shadow: 0 12px 24px rgba(31, 95, 132, .18);
  overflow: hidden;
}

.stage2-video-stage .stage2-video,
.stage2-video-stage .stage2-bilibili-player {
  width: 100%;
  height: 100%;
  border-radius: 0;
  box-shadow: none;
}

.stage2-video-seek-lock {
  position: absolute;
  right: 170px;
  bottom: 0;
  left: 74px;
  z-index: 3;
  height: 24px;
  cursor: not-allowed;
  background: transparent;
}

.stage2-watch-actions {
  display: flex;
  align-items: center;
  justify-content: center;
  width: min(900px, 100%);
  margin-top: 2px;
}

.stage2-bilibili-player {
  border: 0;
}

.stage2-video-player {
  width: min(900px, 100%);
  min-height: min(420px, 54vh);
  border-radius: 24px;
  padding: 28px;
  background:
    radial-gradient(circle at 16% 20%, rgba(255,255,255,.95) 0 9%, transparent 10%),
    linear-gradient(180deg, #a8dcff 0%, #e7f7ff 100%);
  color: #1f5f84;
  box-shadow: 0 12px 24px rgba(31, 95, 132, .16);
  display: grid;
  grid-template-columns: 150px minmax(0, 1fr);
  align-items: center;
  gap: 24px;
}

.stage2-play-icon {
  width: 126px;
  height: 126px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: linear-gradient(180deg, #5eb8ff, #258fd8);
  color: #fff;
  font-size: 54px;
  box-shadow: 0 8px 0 rgba(37, 110, 165, .28);
}

.stage2-video-player h3 {
  margin: 0 0 12px;
  font-size: 28px;
  line-height: 1.2;
  color: #174e71;
}

.stage2-video-player p {
  margin: 0;
  font-size: 21px;
  line-height: 1.75;
  font-weight: 800;
}

.stage2-scene-strip {
  display: flex;
  justify-content: center;
  gap: 10px;
}

.stage2-scene-strip button {
  width: 34px;
  height: 34px;
  border: 0;
  border-radius: 50%;
  background: rgba(255,255,255,.82);
  color: #287bad;
  font-weight: 900;
  cursor: pointer;
}

.stage2-scene-strip button.active {
  background: #4da7e8;
  color: #fff;
}

.stage2-complete-btn {
  border: 0;
  border-radius: 999px;
  background: #4da7e8;
  color: #fff;
  padding: 12px 28px;
  font-size: 19px;
  font-weight: 900;
  box-shadow: 0 6px 0 rgba(37, 110, 165, .28);
  cursor: pointer;
}

.stage2-complete-btn:disabled {
  opacity: .55;
  cursor: not-allowed;
}

.stage2-quiz-box {
  justify-content: flex-start;
  align-items: stretch;
  overflow-y: auto;
  overflow-x: hidden;
}

.stage2-quiz-progress {
  align-self: center;
  border-radius: 999px;
  padding: 7px 18px;
  background: rgba(255,255,255,.9);
  color: #287bad;
  font-size: 18px;
  font-weight: 900;
}

.stage2-quiz-question {
  width: min(900px, 100%);
  margin: 0 auto;
  border-radius: 24px;
  padding: 22px;
  background: rgba(255,255,255,.78);
  box-shadow: 0 10px 20px rgba(31, 95, 132, .12);
}

.stage2-quiz-question h3 {
  margin: 0 0 18px;
  color: #174e71;
  font-size: 24px;
  line-height: 1.45;
  font-weight: 900;
  word-break: break-word;
}

.stage2-quiz-options {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.stage2-quiz-options button {
  min-height: 72px;
  border: 3px solid rgba(96, 174, 226, .35);
  border-radius: 18px;
  padding: 12px;
  display: flex;
  align-items: center;
  gap: 12px;
  background: rgba(255,255,255,.92);
  color: #205d84;
  cursor: pointer;
  text-align: left;
  transition: transform .16s ease, box-shadow .16s ease, border-color .16s ease;
}

.stage2-quiz-options button:hover,
.stage2-quiz-options button.picked {
  transform: translateY(-2px);
  border-color: #4da7e8;
  box-shadow: 0 8px 16px rgba(47, 140, 176, .16);
}

.stage2-quiz-options button span {
  flex: 0 0 auto;
  width: 34px;
  height: 34px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: #4da7e8;
  color: #fff;
  font-weight: 900;
}

.stage2-quiz-options button b {
  min-width: 0;
  font-size: 18px;
  line-height: 1.35;
  word-break: break-word;
}

.stage2-quiz-fill-input {
  display: block;
  width: 100%;
  min-height: 112px;
  box-sizing: border-box;
  resize: vertical;
  border: 3px solid rgba(96, 174, 226, .42);
  border-radius: 18px;
  padding: 18px 20px;
  background: rgba(255, 255, 255, .94);
  color: #174e71;
  font: inherit;
  font-size: 19px;
  line-height: 1.55;
  outline: none;
  transition: border-color .16s ease, box-shadow .16s ease;
}

.stage2-quiz-fill-input::placeholder {
  color: rgba(32, 93, 132, .55);
}

.stage2-quiz-fill-input:focus {
  border-color: #4da7e8;
  box-shadow: 0 0 0 4px rgba(77, 167, 232, .14), 0 8px 16px rgba(47, 140, 176, .12);
}

.stage2-quiz-result {
  width: min(900px, 100%);
  margin: 0 auto;
  border-radius: 24px;
  padding: 24px;
  display: grid;
  gap: 8px;
  justify-items: center;
  background: rgba(255,255,255,.82);
  color: #174e71;
  box-shadow: 0 10px 20px rgba(31, 95, 132, .12);
}

.stage2-quiz-result strong {
  font-size: 42px;
  line-height: 1;
}

.stage2-quiz-result span {
  font-size: 19px;
  font-weight: 900;
}

.stage2-quiz-analysis {
  width: min(900px, 100%);
  margin: 0 auto;
  display: grid;
  gap: 12px;
}

.stage2-quiz-analysis-item {
  border-radius: 18px;
  padding: 14px 16px;
  background: rgba(255,255,255,.78);
  color: #205d84;
  display: grid;
  gap: 6px;
  word-break: break-word;
}

.stage2-quiz-analysis-item.wrong {
  background: rgba(255, 238, 238, .9);
  color: #9d3030;
}

.stage2-quiz-analysis-item p {
  margin: 0;
  line-height: 1.5;
}

@keyframes stage2-pulse {
  0%, 100% { transform: scale(.86); opacity: .62; }
  50% { transform: scale(1.18); opacity: 1; }
}

@keyframes stage2-car-float {
  0%, 100% { transform: translate(44%, -50%) translateY(0) scaleX(-1); }
  50% { transform: translate(44%, -50%) translateY(-8px) scaleX(-1); }
}

@keyframes stage2-confetti-fall {
  0% { transform: translateY(-20px) rotate(0deg); opacity: 1; }
  100% { transform: translateY(620px) rotate(360deg); opacity: 0; }
}

@keyframes stage2-ai-float {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-8px); }
}

.map-wrap { max-width: 760px; margin: 0 auto; min-height: 200px; }
.map-rows { display: flex; flex-direction: column; gap: 34px; }
.map-row {
  display: flex; justify-content: space-around;
  &.reverse { flex-direction: row-reverse; }
}
.node-cell { display: flex; flex-direction: column; align-items: center; width: 130px; position: relative; }
.node-link {
  position: absolute; top: 44px; left: -50%; width: 100%; height: 0;
  border-top: 4px dashed var(--border-color); z-index: 0;
}
.map-row .node-cell:first-child .node-link { display: none; }
.map-row.reverse .node-link { left: auto; right: -50%; }
.map-row.reverse .node-cell:first-child .node-link { display: none; }
.node-btn {
  width: 88px; height: 88px; border-radius: 50%; border: 5px solid #fff;
  cursor: pointer; font-size: 34px; font-weight: 800; z-index: 1;
  box-shadow: var(--shadow); transition: transform 0.15s;
  display: flex; align-items: center; justify-content: center;
  &:hover { transform: scale(1.1); }
  &.done { background: var(--success); color: #fff; }
  &.doing { background: var(--primary); color: #fff; }
  &.pending { background: #d9d9d9; color: #999; }
}
.node-seq { color: #fff; }
.node-title {
  margin-top: 8px; font-weight: 700; text-align: center;
  font-size: calc(var(--font-base) - 2px); max-width: 120px;
}

.mic-bar {
  position: fixed; bottom: 18px; left: 50%; transform: translateX(-50%);
  text-align: center; z-index: 500;
  pointer-events: auto;
}
.mic-btn {
  width: 84px; height: 84px; border-radius: 50%; border: none; cursor: pointer;
  font-size: 40px; background: var(--accent); box-shadow: var(--shadow);
  transition: transform 0.15s;
  &:hover { transform: scale(1.08); }
}
.mic-img-btn {
  width: 96px;
  height: 96px;
  border: 0;
  padding: 0;
  background: transparent;
  cursor: pointer;
  filter: drop-shadow(0 10px 14px rgba(120, 80, 30, .14));
  pointer-events: auto;
}
.mic-img-btn img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
  background: transparent;
}
.mic-img-btn:hover { transform: scale(1.05); }
.mic-tip {
  margin-top: 4px;
  font-weight: 800;
  color: var(--text-main);
  display: flex;
  flex-direction: column;
  align-items: center;
  line-height: 1.12;
}
.mic-pinyin {
  color: #8d6a45;
  font-size: 11px;
  font-weight: 900;
}

.dlg-title { font-size: 22px; font-weight: 800; }
.dlg-point { margin-bottom: 14px; }
.dlg-actions { display: flex; flex-direction: column; gap: 14px; }
.dlg-btn {
  height: 64px; border: none; border-radius: var(--radius-sm); cursor: pointer;
  font-size: 20px; font-weight: 800; color: #fff; transition: transform 0.15s;
  &:hover { transform: scale(1.03); }
  &.story { background: var(--accent); }
  &.anim { background: var(--accent2); }
  &.quiz { background: var(--primary); }
}
.dlg-done { text-align: center; margin-top: 12px; }

:deep(.stage1-learn-dialog .el-dialog) {
  border-radius: 28px;
  overflow: visible;
  background: transparent;
  box-shadow: 0 22px 44px rgba(211, 92, 134, .22);
  z-index: 3000;
}
:deep(.stage1-learn-dialog .el-dialog__header) {
  display: none;
}
:deep(.stage1-learn-dialog .el-dialog__body) {
  padding: 0;
}
.learn-shell {
  position: relative;
  height: min(680px, 86vh);
  min-height: 0;
  max-height: min(680px, 86vh);
  padding: 16px 30px 88px;
  border: 8px solid #ffd0df;
  border-radius: 28px;
  background: #ffd7e8;
  color: #6b3752;
  overflow: visible;
}
.learn-top {
  position: relative;
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 54px;
  margin-bottom: 8px;
}
.learn-top h2 {
  margin: -4px 64px 0;
  max-width: min(680px, 70%);
  color: #713655;
  font-size: 30px;
  line-height: 1.18;
  font-weight: 900;
  text-align: center;
}
.storybook-shell {
  display: grid;
  grid-template-rows: 42px minmax(0, 1fr);
  padding: 8px 30px 76px;
  overflow: hidden;
}
.storybook-shell .learn-top {
  min-height: 42px;
  margin-bottom: 2px;
}
.storybook-shell .learn-top h2 {
  margin: 0 64px;
  font-size: 26px;
  line-height: 1.1;
}
.chat-heading { display:flex; flex-direction:column; align-items:center; gap:2px; }
.chat-heading small { color:#a55879; font-size:11px; line-height:1.1; font-weight:800; }
.close-learn {
  position: fixed;
  top: max(18px, calc((100vh - min(680px, 86vh)) / 2 - 14px));
  right: calc(7vw - 12px);
  z-index: 100000;
  width: 52px;
  height: 52px;
  border: 0;
  border-radius: 50%;
  background: #fff;
  color: #e60000;
  font-size: 38px;
  line-height: 46px;
  font-weight: 900;
  box-shadow: 0 6px 0 rgba(230, 0, 0, .22), 0 8px 18px rgba(120, 0, 0, .18);
  cursor: pointer;
}
.close-learn:hover { transform: scale(1.06); }
.restart-btn {
  position: absolute;
  left: 24px;
  bottom: 24px;
  z-index: 4;
  width: 250px;
  border: 0;
  border-radius: 24px;
  background: #fff4fa;
  color: #884867;
  padding: 8px 14px 10px;
  box-shadow: 0 6px 0 rgba(204, 111, 150, .22);
  cursor: pointer;
  font-weight: 900;
}
.restart-btn:hover { transform: translateY(-2px); }
.read-aloud-btn {
  position: absolute;
  right: 200px;
  bottom: 14px;
  z-index: 4;
  width: 180px;
  border: 0;
  border-radius: 24px;
  background: #fff4fa;
  color: #884867;
  padding: 8px 14px 10px;
  box-shadow: 0 6px 0 rgba(204, 111, 150, .22);
  cursor: pointer;
  font-weight: 900;
}
.read-aloud-btn:hover { transform: translateY(-2px); }
.direct-game-btn {
  position: absolute;
  right: 12px;
  bottom: 14px;
  z-index: 4;
  width: 180px;
  border: 0;
  border-radius: 24px;
  background: #fff4fa;
  color: #884867;
  padding: 8px 14px 10px;
  box-shadow: 0 6px 0 rgba(204, 111, 150, .22);
  cursor: pointer;
  font-weight: 900;
}
.direct-game-btn:hover { transform: translateY(-2px); }
.direct-game-pinyin {
  display: block;
  margin-bottom: 2px;
  color: #b46a8a;
  font-size: 10px;
  line-height: 1.1;
  white-space: nowrap;
}
.restart-pinyin {
  display: block;
  margin-bottom: 2px;
  color: #b46a8a;
  font-size: 10px;
  line-height: 1.1;
  white-space: nowrap;
}
.read-aloud-pinyin {
  display: block;
  margin-bottom: 2px;
  color: #b46a8a;
  font-size: 10px;
  line-height: 1.1;
}
.learn-actions button {
  border: 0;
  border-radius: 999px;
  background: linear-gradient(#fff7fb, #ff8ebe);
  color: #fff;
  font-size: 34px;
  font-weight: 900;
  box-shadow: 0 6px 0 rgba(204, 111, 150, .32);
  cursor: pointer;
}
.learn-actions button:disabled {
  opacity: .5;
  cursor: not-allowed;
}
.storybook-reader,
.game-reader {
  max-width: min(1040px, 100%);
  margin: 0 auto;
}
.storybook-shell .storybook-reader {
  width: 100%;
  height: 100%;
  min-width: 0;
  min-height: 0;
  display: grid;
  grid-template-rows: minmax(0, 1fr) auto;
  gap: 8px;
}
.game-board {
  position: relative;
  height: calc(min(680px, 86vh) - 178px);
  min-height: 0;
  border: 6px solid rgba(255,255,255,.86);
  border-radius: 26px;
  color: #563619;
  padding: 24px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  overflow: hidden;
}
.storybook-scene {
  position: relative;
  height: clamp(250px, 52vh, 540px);
  border: 6px solid rgba(255,255,255,.86);
  border-radius: 26px;
  padding: 8px;
  overflow: hidden;
  transition: background-color .4s ease;
}
.storybook-shell .storybook-scene {
  width: auto;
  height: 100%;
  aspect-ratio: var(--story-ratio, 16 / 9);
  max-width: 100%;
  max-height: 100%;
  box-sizing: border-box;
  align-self: center;
  justify-self: center;
  min-width: 0;
  min-height: 0;
  display: grid;
  place-items: center;
  padding: 6px;
  border-width: 5px;
}
.storybook-art {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
}
.storybook-art.illustrated { background: rgba(255, 255, 255, .12); }
.storybook-art img {
  display: block;
  width: auto;
  height: auto;
  max-width: 100%;
  max-height: 100%;
  object-fit: contain !important;
  object-position: center;
}
.storybook-emoji { font-size: 132px; filter: drop-shadow(0 12px 8px rgba(86, 54, 25, .16)); }
.storybook-copy {
  max-width: min(860px, calc(100% - 22px));
  margin: 10px auto 0;
  padding: 10px 18px;
  border-radius: 18px;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  background: rgba(255, 255, 255, .9);
  box-shadow: 0 8px 20px rgba(86, 54, 25, .12);
}
.storybook-shell .storybook-copy {
  margin: 0 auto;
  padding: 8px 16px;
}
.storybook-copy p,
.game-board h2 {
  margin: 0;
  max-width: 860px;
  font-size: 24px;
  line-height: 1.38;
  font-weight: 900;
}
.game-question-copy {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}
.game-question-pinyin,
.tile-pinyin {
  color: #a55879;
  font-size: 14px;
  font-weight: 800;
  line-height: 1.2;
}
.storybook-shell .storybook-copy p { font-size: 20px; line-height: 1.25; }
.story-pinyin { margin-top: 5px; color: #a55879; font-size: 14px; font-weight: 800; line-height: 1.25; }
.storybook-shell .story-pinyin { margin-top: 3px; font-size: 12px; }
.story-done-panel {
  position: static;
  max-width: min(720px, calc(100% - 22px));
  margin: 10px auto 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  border-radius: 24px;
  background: rgba(255, 255, 255, .88);
  color: #7a3d5a;
  padding: 14px 20px;
  box-shadow: 0 10px 22px rgba(203, 89, 135, .18);
}
.storybook-shell .story-done-panel {
  position: absolute;
  top: 50%;
  left: 50%;
  z-index: 12;
  width: min(600px, calc(100% - 56px));
  box-sizing: border-box;
  margin: 0;
  transform: translate(-50%, -50%);
  background: rgba(255, 255, 255, .96);
}
.story-done-panel strong {
  font-size: 24px;
  font-weight: 900;
}
.story-done-panel button {
  margin-top: 4px;
  border: 0;
  border-radius: 999px;
  background: #ff78aa;
  color: #fff;
  padding: 10px 22px;
  font-size: 18px;
  font-weight: 900;
  cursor: pointer;
}
.game-badge {
  align-self: flex-start;
  border-radius: 999px;
  background: #fff4a8;
  color: #8b4d1d;
  padding: 7px 15px;
  font-weight: 900;
  margin-bottom: 18px;
}
.game-options {
  width: min(760px, 100%);
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 12px;
  margin-top: 14px;
}
.game-options button {
  min-height: 100px;
  border: 4px solid rgba(255,255,255,.92);
  border-radius: 22px;
  background: linear-gradient(180deg, #fffafc, #ffe8f2);
  color: #73405a;
  font-size: 16px;
  font-weight: 900;
  padding: 10px;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  box-shadow: 0 5px 0 rgba(207, 118, 154, .22);
}
.game-options button.picked {
  background: linear-gradient(180deg, #fff6b8, #ffd1e4);
  transform: scale(1.03);
}
.tile-icon {
  font-size: 42px;
  line-height: 1;
}
.tile-label {
  max-width: 100%;
  color: #73405a;
  font-size: 15px;
  line-height: 1.25;
  white-space: normal;
}
.tile-copy {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
  max-width: 100%;
}
.tile-pinyin { font-size: 12px; }
.game-feedback {
  margin: 8px 0 0;
  color: #9b4c70;
  font-size: 16px;
  font-weight: 900;
}
.game-result-page {
  height: calc(min(680px, 86vh) - 126px);
  min-height: 0;
  padding: 8px 14px 18px;
  box-sizing: border-box;
  overflow-y: auto;
  scrollbar-color: #ff86b5 rgba(255, 255, 255, .62);
  scrollbar-width: thin;
}
.game-result-page::-webkit-scrollbar { width: 10px; }
.game-result-page::-webkit-scrollbar-track {
  border-radius: 999px;
  background: rgba(255, 255, 255, .62);
}
.game-result-page::-webkit-scrollbar-thumb {
  border: 2px solid rgba(255, 255, 255, .72);
  border-radius: 999px;
  background: #ff86b5;
}
.game-result-summary {
  width: min(880px, 100%);
  margin: 0 auto 14px;
  padding: 18px 22px;
  box-sizing: border-box;
  border: 5px solid rgba(255, 255, 255, .88);
  border-radius: 24px;
  display: grid;
  justify-items: center;
  gap: 6px;
  background: linear-gradient(180deg, rgba(255, 249, 213, .96), rgba(255, 221, 238, .94));
  color: #7d3f5d;
  text-align: center;
  box-shadow: 0 8px 18px rgba(203, 89, 135, .16);
}
.game-result-stars {
  color: #ffb22c;
  font-size: 23px;
  letter-spacing: 0;
}
.game-result-summary strong { font-size: 30px; }
.game-result-summary b { color: #e75594; font-size: 34px; }
.game-result-summary p {
  margin: 0;
  font-size: 17px;
  font-weight: 900;
  line-height: 1.5;
}
.game-result-list {
  width: min(880px, 100%);
  margin: 0 auto;
  display: grid;
  gap: 12px;
}
.game-result-item {
  padding: 14px 18px;
  border: 4px solid rgba(255, 255, 255, .88);
  border-radius: 20px;
  display: grid;
  gap: 6px;
  background: rgba(236, 255, 241, .9);
  color: #44664f;
  box-shadow: 0 6px 14px rgba(81, 148, 105, .12);
}
.game-result-item.wrong {
  background: rgba(255, 239, 244, .94);
  color: #984b69;
  box-shadow: 0 6px 14px rgba(190, 85, 126, .12);
}
.game-result-pinyin {
  color: #a55879;
  font-size: 12px;
  font-weight: 800;
  line-height: 1.25;
}
.game-result-item h3,
.game-result-item p { margin: 0; }
.game-result-item h3 { font-size: 19px; line-height: 1.45; }
.game-result-item p { font-size: 15px; font-weight: 800; line-height: 1.5; }
.game-result-answer-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 22px;
  font-size: 15px;
  font-weight: 800;
}
.game-result-close {
  display: block;
  min-width: 180px;
  height: 50px;
  margin: 18px auto 0;
  border: 0;
  border-radius: 999px;
  background: linear-gradient(180deg, #ff9cc1, #f2669c);
  color: #fff;
  font-size: 18px;
  font-weight: 900;
  box-shadow: 0 6px 0 rgba(204, 87, 133, .3);
  cursor: pointer;
}
.learn-actions {
  position: absolute;
  left: 50%;
  bottom: 14px;
  transform: translateX(-50%);
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 22px;
  font-size: 22px;
  font-weight: 900;
  color: #8e4d6a;
}
.arrow-btn {
  width: 58px;
  height: 58px;
  padding: 0;
  display: grid;
  place-items: center;
}
.storybook-shell .restart-btn { bottom: 14px; }
.confetti-layer {
  position: fixed;
  inset: 0;
  z-index: 10020;
  pointer-events: none;
  overflow: hidden;
}
.confetti-layer span {
  position: absolute;
  left: calc(var(--x) * 1%);
  top: -36px;
  font-size: 24px;
  animation: confetti-fall 1.55s ease-out forwards;
  animation-delay: calc(var(--d) * .045s);
}
.fireworks-layer {
  position: fixed;
  inset: 0;
  z-index: 10030;
  pointer-events: none;
  overflow: hidden;
}
.firework-burst {
  position: absolute;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #fff8aa;
  box-shadow:
    0 -74px #fff5a0,
    52px -52px #ff9dc8,
    74px 0 #9cecff,
    52px 52px #c9b4ff,
    0 74px #ffb55f,
    -52px 52px #90f0c5,
    -74px 0 #ffe579,
    -52px -52px #ff91b7;
  opacity: 0;
  transform: scale(.08);
  animation: firework-burst 1.45s ease-out var(--delay, 0s) forwards;
}
.firework-burst:nth-child(1) { left: 25%; top: 36%; }
.firework-burst:nth-child(2) { left: 52%; top: 23%; }
.firework-burst:nth-child(3) { left: 77%; top: 42%; }
@keyframes firework-burst {
  0% { opacity: 0; transform: scale(.08); }
  20% { opacity: 1; }
  82% { opacity: .95; }
  100% { opacity: 0; transform: scale(1.06); }
}
@keyframes confetti-fall {
  0% { transform: translateY(-20px) rotate(0deg); opacity: 1; }
  100% { transform: translateY(690px) rotate(380deg); opacity: 0; }
}

.chat-shell {
  padding-bottom: 28px;
}
.kid-chat-box {
  height: calc(min(680px, 86vh) - 104px);
  border: 6px solid rgba(255,255,255,.86);
  border-radius: 26px;
  background: #ffd7e8;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.kid-chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 22px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.kid-msg {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}
.kid-msg.user {
  flex-direction: row-reverse;
}
.kid-avatar {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: #fff7fb;
  font-size: 24px;
  box-shadow: 0 4px 0 rgba(207, 118, 154, .18);
  flex-shrink: 0;
}
.kid-bubble {
  max-width: 76%;
  border-radius: 22px;
  background: rgba(255,255,255,.9);
  color: #6b3752;
  padding: 14px 18px;
  font-size: 18px;
  line-height: 1.55;
  font-weight: 800;
  box-shadow: 0 5px 0 rgba(207, 118, 154, .16);
}
.kid-bubble-text,
.kid-bubble-pinyin { display: block; }
.kid-bubble-pinyin {
  margin-top: 5px;
  color: #a55879;
  font-size: 12px;
  line-height: 1.25;
  font-weight: 800;
}
.kid-msg.user .kid-bubble {
  background: #ff8ebe;
  color: #fff;
}
.kid-msg.user .kid-bubble-pinyin { color: rgba(255, 255, 255, .82); }
.kid-chat-input {
  height: 82px;
  border-top: 4px solid rgba(255,255,255,.7);
  padding: 12px 16px;
  display: flex;
  align-items: center;
  gap: 12px;
  background: rgba(255, 244, 250, .72);
}
.kid-chat-input input {
  flex: 1;
  min-width: 0;
  height: 48px;
  border: 0;
  border-radius: 999px;
  padding: 0 20px;
  color: #6b3752;
  background: #fff;
  font-size: 18px;
  font-weight: 800;
  outline: none;
}
.kid-voice-btn,
.kid-send-btn {
  height: 48px;
  border: 0;
  border-radius: 999px;
  background: #ff78aa;
  color: #fff;
  font-size: 18px;
  font-weight: 900;
  cursor: pointer;
  box-shadow: 0 5px 0 rgba(204, 111, 150, .3);
}
.kid-voice-btn {
  width: 54px;
  font-size: 24px;
}
.kid-voice-btn.listening {
  background: #ff2b2b;
  animation: voice-listening 1s ease-in-out infinite;
}
.kid-send-btn {
  padding: 0 22px;
}
.kid-send-btn:disabled {
  opacity: .55;
  cursor: not-allowed;
}
@keyframes voice-listening {
  0%, 100% { transform: scale(1); box-shadow: 0 5px 0 rgba(204, 111, 150, .3); }
  50% { transform: scale(1.08); box-shadow: 0 8px 18px rgba(255, 43, 43, .34); }
}

.hk-stage2 .mic-btn { width: 72px; height: 72px; font-size: 34px; }

@media (max-width: 980px) {
  .stage1-carousel-wrap {
    grid-template-columns: 82px minmax(0, 1fr) 82px;
    min-height: 420px;
  }
  .film-board { width: 100%; }
  .nav-animal img { width: 82px; }
  .mini-deco { display: none; }
  .cover-main { font-size: 60px; }
  .cover-hanzi { font-size: 22px; }
}

@media (max-width: 700px) {
  .home-kids { padding-left: 10px; padding-right: 10px; }
  .stage1-carousel-wrap {
    grid-template-columns: 1fr;
    gap: 0;
  }
  .nav-animal {
    position: absolute;
    z-index: 4;
    top: 50%;
    transform: translateY(-50%);
  }
  .nav-animal:hover { transform: translateY(-50%) scale(1.04); }
  .nav-prev { left: 2px; }
  .nav-next { right: 2px; }
  .film-board {
    width: 100%;
    min-width: 0;
  }
  .film-window {
    left: 14%;
    right: 12%;
    top: 24.8%;
    bottom: 21.2%;
  }
  .resource-info strong { font-size: 18px; }
  .game-options { grid-template-columns: 1fr; }
  .storybook-scene p,
  .game-board h2 { font-size: 22px; }
}

:deep(.stage2-blue-dialog .el-dialog) {
  background: transparent !important;
}

:deep(.stage2-blue-dialog .el-dialog__body) {
  background: transparent !important;
}

.learn-shell.stage2-shell {
  border-color: #bfe3ff !important;
  background: #d9f0ff !important;
  color: #1f5f84 !important;
  box-shadow: 0 22px 44px rgba(41, 126, 190, .22);
}

.learn-shell.stage2-shell .learn-top h2 {
  color: #1f5f84 !important;
}

.stage2-blue-dialog .kid-chat-box,
.stage2-blue-dialog .stage2-media-box {
  background: #d9f0ff !important;
  border-color: rgba(255,255,255,.88) !important;
}

.stage2-blue-dialog .kid-chat-input {
  background: rgba(221, 243, 255, .9) !important;
  border-top-color: rgba(255,255,255,.78) !important;
}

.stage2-blue-dialog .kid-bubble {
  color: #1f5f84 !important;
  background: rgba(255,255,255,.92) !important;
}

.stage2-blue-dialog .kid-msg.user .kid-bubble,
.stage2-blue-dialog .kid-send-btn,
.stage2-blue-dialog .kid-voice-btn {
  background: #4da7e8 !important;
  color: #fff !important;
}
</style>
