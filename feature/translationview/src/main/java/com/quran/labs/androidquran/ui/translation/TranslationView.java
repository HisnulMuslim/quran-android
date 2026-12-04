package com.quran.labs.androidquran.ui.translation;

import android.content.Context;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.DisplayCutoutCompat;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.quran.data.model.SuraAyah;
import com.quran.data.model.highlight.HighlightType;
import com.quran.data.model.selection.SelectionIndicator;
import com.quran.data.model.selection.SelectionRectangle;
import com.quran.labs.androidquran.common.LocalTranslationDisplaySort;
import com.quran.labs.androidquran.common.QuranAyahInfo;
import com.quran.labs.androidquran.common.TranslationMetadata;
import com.quran.labs.androidquran.ui.helpers.TactileFeedback;
import com.quran.mobile.feature.translationview.ArabicBasmallahHelper;
import com.quran.mobile.feature.translationview.R;
import com.quran.mobile.feature.translationview.TranslationHighlightTypes;
import com.quran.mobile.feature.translationview.TranslationSelectionController;
import com.quran.mobile.feature.translationview.TranslationViewDependencies;
import com.quran.mobile.feature.translationview.TranslationViewHostProvider;
import com.quran.mobile.feature.translationview.TranslationViewStyleSettings;
import com.quran.mobile.translation.model.LocalTranslation;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.GestureDetector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.chrisbanes.insetter.Insetter;

public class TranslationView extends FrameLayout implements View.OnClickListener,
    TranslationAdapter.OnVerseSelectedListener, TranslationAdapter.OnJumpToAyahListener {
  private final TranslationAdapter translationAdapter;
  private final RecyclerView translationRecycler;

  private SuraAyah selectedAyah;
  private int selectedAyahId = -1;
  private final Set<Integer> selectedAyahIds = new HashSet<>();
  private OnClickListener onClickListener;
  private final LinearLayoutManager layoutManager;
  private TranslationSelectionController pageController;
  private LocalTranslation[] localTranslations;
  private SpacerDecoration spacerDecoration;
  private ScaleGestureDetector scaleGestureDetector;
  private GestureDetector doubleTapDetector;
  private boolean isDraggingRows = false;
  private int rowDragBaseMinId = 0;
  private int rowDragBaseMaxId = 0;
  private QuranAyahInfo rowDragStartAyah = null;
  private QuranAyahInfo rowDragLastAyah = null;
  private int lastReportedVisibleAyahId = -1;
  private Boolean lastReportedAtBottom = null;
  private int extraTopPaddingPx = 0;
  private int extraBottomPaddingPx = 0;
  private boolean isFrontispieceMode = false;

  public TranslationView(Context context) {
    this(context, null);
  }

  public TranslationView(Context context, AttributeSet attrs) {
    this(context, attrs, 0);
  }

  public TranslationView(Context context, AttributeSet attrs, int defStyleAttr) {
    super(context, attrs, defStyleAttr);
    translationRecycler = new RecyclerView(context);
    layoutManager = new LinearLayoutManager(context);
    translationRecycler.setLayoutManager(layoutManager);
    translationRecycler.setItemAnimator(new DefaultItemAnimator());
    translationAdapter = new TranslationAdapter(context, translationRecycler, this, this, this);
    translationRecycler.setAdapter(translationAdapter);
    addView(translationRecycler, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);

    GestureDetector emptySpaceDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
      @Override
      public boolean onSingleTapUp(MotionEvent e) {
        View child = translationRecycler.findChildViewUnder(e.getX(), e.getY());
        if (child == null) {
          if (hasActiveSelection()) {
            onDeselectAndToggleActionBar();
            return true;
          }
          TactileFeedback.click(TranslationView.this);
          if (onClickListener != null) {
            onClickListener.onClick(TranslationView.this);
            return true;
          }
        }
        return false;
      }
    });

    GestureDetector rowLongPressDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
      @Override
      public boolean onDown(MotionEvent e) {
        return true;
      }

      @Override
      public void onLongPress(MotionEvent e) {
        if (isDraggingRows) return;
        View child = translationRecycler.findChildViewUnder(e.getX(), e.getY());
        if (child != null) {
          int pos = translationRecycler.getChildAdapterPosition(child);
          if (pos != RecyclerView.NO_POSITION && pos < translationAdapter.getItemCount()) {
            TranslationViewRow row = translationAdapter.getItemAt(pos);
            if (row != null && row.getAyahInfo() != null &&
                row.getType() != TranslationViewRow.Type.SURA_HEADER &&
                row.getType() != TranslationViewRow.Type.BASMALLAH &&
                row.getType() != TranslationViewRow.Type.SPACER &&
                row.getType() != TranslationViewRow.Type.FOOTER_ORNAMENT &&
                !(row.getType() == TranslationViewRow.Type.QURAN_TEXT && row.getData() != null)) {
              translationAdapter.recordLongPressPoint(
                  Math.round(e.getY()),
                  row.getType() == TranslationViewRow.Type.TRANSLATION_TEXT
              );
              onVerseLongPressed(row.getAyahInfo());
            }
          }
        }
      }
    });

    translationRecycler.addOnItemTouchListener(new RecyclerView.SimpleOnItemTouchListener() {
      @Override
      public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
        if (!isDraggingRows) {
          emptySpaceDetector.onTouchEvent(e);
          rowLongPressDetector.onTouchEvent(e);
        }
        if (isDraggingRows) {
          if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            handleRowDragMove(e.getX(), e.getY());
            return true;
          } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            finishRowDrag();
            return true;
          }
        }
        return false;
      }

      @Override
      public void onTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
        if (isDraggingRows) {
          if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            handleRowDragMove(e.getX(), e.getY());
          } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            finishRowDrag();
          }
        }
      }
    });

    scaleGestureDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
      private float accumulatedScale = 1.0f;
      private long lastStepTime = 0;

      @Override
      public boolean onScaleBegin(ScaleGestureDetector detector) {
        accumulatedScale = 1.0f;
        lastStepTime = System.currentTimeMillis();
        if (getParent() != null) {
          getParent().requestDisallowInterceptTouchEvent(true);
        }
        return true;
      }

      @Override
      public boolean onScale(ScaleGestureDetector detector) {
        accumulatedScale *= detector.getScaleFactor();
        long now = System.currentTimeMillis();

        if (now - lastStepTime >= 80) {
          if (accumulatedScale >= 1.05f) {
            adjustFontSizes(1);
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            accumulatedScale = 1.0f;
            lastStepTime = now;
          } else if (accumulatedScale <= 0.95f) {
            adjustFontSizes(-1);
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            accumulatedScale = 1.0f;
            lastStepTime = now;
          }
        }
        return true;
      }

      @Override
      public void onScaleEnd(ScaleGestureDetector detector) {
        accumulatedScale = 1.0f;
        if (getParent() != null) {
          getParent().requestDisallowInterceptTouchEvent(false);
        }
      }
    });

    doubleTapDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
      @Override
      public boolean onDoubleTap(MotionEvent e) {
        TranslationViewDependencies hostDeps = TranslationViewHostProvider.INSTANCE.resolve(getContext());
        hostDeps.resetTextSizes(getContext());
        performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM);
        hostDeps.onRefreshPages(getContext());
        if (translationAdapter != null) {
          translationAdapter.refresh(hostDeps.currentStyleSettings(getContext()));
        }
        return true;
      }
    });

    translationRecycler.addOnScrollListener(new RecyclerView.OnScrollListener() {
      boolean isDragging = false;

      @Override
      public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
        super.onScrolled(recyclerView, dx, dy);

        // do not modify the RecyclerView from this method or any method called from
        // the onScrolled listener, since most modification methods cannot be called
        // while the RecyclerView is computing layout or scrolling
        if (selectedAyah != null && isDragging) {
          updateAyahToolBarPosition();
        }
        dispatchScrollMetrics();
      }

      @Override
      public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
        super.onScrollStateChanged(recyclerView, newState);
        isDragging = newState == RecyclerView.SCROLL_STATE_DRAGGING;
        if (selectedAyah != null && newState == RecyclerView.SCROLL_STATE_IDLE) {
          updateAyahToolBarPosition();
        }
        if (newState == RecyclerView.SCROLL_STATE_IDLE) {
          dispatchScrollMetrics();
        }
      }
    });

    Insetter.builder()
        .setOnApplyInsetsListener((view, insets, initialState) -> {
          final DisplayCutoutCompat cutout = insets.getDisplayCutout();
          if (cutout != null) {
            final int topSafeOffset = cutout.getSafeInsetTop();
            final int bottomSafeOffset = cutout.getSafeInsetBottom();
            final int horizontalSafeOffset =
                Math.max(cutout.getSafeInsetLeft(), cutout.getSafeInsetRight());

            if (spacerDecoration == null) {
              spacerDecoration = new SpacerDecoration(topSafeOffset, bottomSafeOffset);
              translationRecycler.addItemDecoration(spacerDecoration);
            } else {
              if (spacerDecoration.setOffsets(topSafeOffset, bottomSafeOffset)) {
                translationRecycler.invalidateItemDecorations();
              }
            }

            setPadding(horizontalSafeOffset, 0, horizontalSafeOffset, 0);
          }
        })
        .applyToView(this);
  }

  public void setPageController(TranslationSelectionController controller) {
    this.pageController = controller;
  }

  public void setSelectOnSingleTap(boolean enabled) {
    translationAdapter.setSelectOnSingleTap(enabled);
  }

  public void setExtraBottomPadding(int px) {
    setExtraPadding(extraTopPaddingPx, px);
  }

  public void setExtraPadding(int topPx, int bottomPx) {
    int safeTop = Math.max(0, topPx);
    int safeBottom = Math.max(0, bottomPx);
    if (extraTopPaddingPx == safeTop && extraBottomPaddingPx == safeBottom) return;
    boolean wasAtTop = !translationRecycler.canScrollVertically(-1);
    extraTopPaddingPx = safeTop;
    extraBottomPaddingPx = safeBottom;
    if (isFrontispieceMode) {
      setPadding(0, safeTop, 0, safeBottom);
    } else if (translationRecycler.getBackground() == null) {
      translationRecycler.setPadding(0, safeTop, 0, safeBottom);
      translationRecycler.setClipToPadding(false);
      if (wasAtTop) {
        layoutManager.scrollToPositionWithOffset(0, 0);
      }
    }
    post(this::dispatchScrollMetrics);
  }

  private void dispatchScrollMetrics() {
    if (pageController == null) return;
    QuranAyahInfo topInfo = resolveTopVisibleAyahInfo();
    if (topInfo != null && topInfo.ayahId != lastReportedVisibleAyahId) {
      lastReportedVisibleAyahId = topInfo.ayahId;
      pageController.onVisibleAyahChanged(new SuraAyah(topInfo.sura, topInfo.ayah));
    }
    int total = translationAdapter.getItemCount();
    int lastPos = layoutManager.findLastVisibleItemPosition();
    boolean atBottom = total > 0 && (!translationRecycler.canScrollVertically(1) || lastPos >= total - 1);
    if (!Boolean.valueOf(atBottom).equals(lastReportedAtBottom)) {
      lastReportedAtBottom = atBottom;
      pageController.onBottomStateChanged(atBottom);
    }
  }

  @Nullable
  private QuranAyahInfo resolveTopVisibleAyahInfo() {
    int total = translationAdapter.getItemCount();
    if (total <= 0) return null;
    float density = getResources().getDisplayMetrics().density;
    int topCutoffPx = translationRecycler.getPaddingTop() + (int) (24f * density);
    QuranAyahInfo fallback = null;

    int childCount = layoutManager.getChildCount();
    for (int i = 0; i < childCount; i++) {
      View child = layoutManager.getChildAt(i);
      if (child == null) continue;
      int pos = translationRecycler.getChildAdapterPosition(child);
      if (pos == RecyclerView.NO_POSITION || pos < 0 || pos >= total) continue;
      TranslationViewRow row = translationAdapter.getItemAt(pos);
      if (row == null || row.getAyahInfo() == null) continue;

      if (row.getType() == TranslationViewRow.Type.QURAN_TEXT && row.getData() instanceof Spanned) {
        QuranAyahInfo continuousInfo = resolveContinuousVisibleAyah(child, (Spanned) row.getData());
        if (continuousInfo != null) {
          return continuousInfo;
        }
      }

      if (fallback == null) {
        fallback = row.getAyahInfo();
      }
      int type = row.getType();
      if (type == TranslationViewRow.Type.SPACER || type == TranslationViewRow.Type.FOOTER_ORNAMENT) {
        continue;
      }
      if (child.getBottom() > topCutoffPx) {
        return row.getAyahInfo();
      }
    }

    if (fallback != null) return fallback;
    int firstPos = layoutManager.findFirstVisibleItemPosition();
    if (firstPos >= 0 && firstPos < total) {
      TranslationViewRow row = translationAdapter.getItemAt(firstPos);
      if (row != null) return row.getAyahInfo();
    }
    return null;
  }

  @Nullable
  private QuranAyahInfo resolveContinuousVisibleAyah(@NonNull View child, @NonNull Spanned spanned) {
    View tvRaw = child.findViewById(R.id.text);
    if (!(tvRaw instanceof android.widget.TextView)) return null;
    android.widget.TextView tv = (android.widget.TextView) tvRaw;
    android.text.Layout layout = tv.getLayout();
    if (layout == null || layout.getLineCount() <= 0) return null;

    float density = getResources().getDisplayMetrics().density;
    int focalY = translationRecycler.getPaddingTop() + (int) (36f * density);
    int tvTopInChild = (tv == child) ? 0 : tv.getTop();
    int localY = focalY - child.getTop() - tvTopInChild - tv.getTotalPaddingTop();
    localY = Math.max(0, Math.min(layout.getHeight() - 1, localY));
    int line = layout.getLineForVertical(localY);
    int lineStart = layout.getLineStart(line);
    int lineEnd = layout.getLineEnd(line);
    int probeOffset = lineStart + Math.max(0, (lineEnd - lineStart) / 2);

    AyahIdSpan[] spans = spanned.getSpans(0, spanned.length(), AyahIdSpan.class);
    if (spans == null || spans.length == 0) return null;
    for (AyahIdSpan span : spans) {
      int start = spanned.getSpanStart(span);
      int end = spanned.getSpanEnd(span);
      if (probeOffset >= start && probeOffset < end) {
        return new QuranAyahInfo(span.sura, span.ayah, null, Collections.emptyList(), span.ayahId);
      }
    }
    AyahIdSpan closest = spans[0];
    int bestDist = Integer.MAX_VALUE;
    for (AyahIdSpan span : spans) {
      int start = spanned.getSpanStart(span);
      int end = spanned.getSpanEnd(span);
      int dist = probeOffset < start ? (start - probeOffset) : (probeOffset >= end ? (probeOffset - end + 1) : 0);
      if (dist < bestDist) {
        bestDist = dist;
        closest = span;
      }
    }
    return new QuranAyahInfo(closest.sura, closest.ayah, null, Collections.emptyList(), closest.ayahId);
  }

  public void setVerses(@NonNull LocalTranslation[] translations,
                        @NonNull List<QuranAyahInfo> verses) {
    final TranslationViewDependencies hostDeps = TranslationViewHostProvider.INSTANCE.resolve(getContext());
    final TranslationViewStyleSettings styleSettings = hostDeps.currentStyleSettings(getContext());

    List<TranslationViewRow> rows = new ArrayList<>();
    int currentSura = -1;
    boolean wantTranslationHeaders = translations.length > 1;

    boolean onlyArabic = translations.length == 0 || !styleSettings.isIncludeTranslation();
    int page = verses.isEmpty() ? 0 : hostDeps.getPageFromSuraAyah(verses.get(0).sura, verses.get(0).ayah);
    // Frontispiece framing applies to Al-Fatihah or a standalone Page 2 slice (2:1..5),
    // not when a full-surah reader loads all 286 ayahs of Al-Baqarah starting on page 2.
    boolean wasFrontispiece = isFrontispieceMode;
    boolean isFrontispiece = onlyArabic && (page == 1 || (page == 2 && verses.size() <= 7));
    isFrontispieceMode = isFrontispiece;
    setBackground(null);

    if (isFrontispiece) {
      setPadding(0, extraTopPaddingPx, 0, extraBottomPaddingPx);
      float density = getResources().getDisplayMetrics().density;
      int padH = (int) (14 * density);
      int padV = (int) (14 * density);
      int marginH = (int) (8 * density);
      int marginV = (int) (12 * density);
      FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
          LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER_VERTICAL);
      lp.setMargins(marginH, marginV, marginH, marginV);
      translationRecycler.setLayoutParams(lp);
      translationRecycler.setPadding(padH, padV, padH, padV);
      translationRecycler.setClipToPadding(false);
      translationRecycler.setBackgroundResource(R.drawable.frontispiece_frame);
    } else {
      setPadding(0, 0, 0, 0);
      FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
          LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
      translationRecycler.setLayoutParams(lp);
      translationRecycler.setPadding(0, extraTopPaddingPx, 0, extraBottomPaddingPx);
      translationRecycler.setClipToPadding(false);
      translationRecycler.setBackground(null);
    }
    
    if (onlyArabic) {
      SpannableStringBuilder currentSuraText = null;
      QuranAyahInfo suraHeaderVerse = null;
      List<kotlin.ranges.IntRange> ayahRanges = new ArrayList<>();
      List<Integer> ayahIds = new ArrayList<>();
      List<Integer> ayahNumbers = new ArrayList<>();
      
      for (int i = 0, size = verses.size(); i < size; i++) {
        QuranAyahInfo verse = verses.get(i);
        int sura = verse.sura;
        
        if (sura != currentSura) {
          if (currentSuraText != null && currentSuraText.length() > 0) {
            SpannableString finalStr = new SpannableString(currentSuraText);
            for (int k = 0; k < ayahRanges.size(); k++) {
              finalStr.setSpan(new AyahIdSpan(suraHeaderVerse.sura, ayahNumbers.get(k), ayahIds.get(k)), ayahRanges.get(k).getStart(), ayahRanges.get(k).getEndInclusive() + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            rows.add(new TranslationViewRow(TranslationViewRow.Type.QURAN_TEXT, suraHeaderVerse, finalStr, -1, null, null, true, ayahRanges));
            rows.add(new TranslationViewRow(TranslationViewRow.Type.SPACER, suraHeaderVerse));
          }
          
          if (verse.ayah == 1 || isFrontispiece) {
            rows.add(new TranslationViewRow(TranslationViewRow.Type.SURA_HEADER, verse,
                hostDeps.getSuraName(getContext(), sura, true),
                hostDeps.getSuraListMetaString(getContext(), sura)));
          }
          currentSura = sura;
          suraHeaderVerse = verse;
          currentSuraText = new SpannableStringBuilder();
          ayahRanges = new ArrayList<>();
          ayahIds = new ArrayList<>();
          ayahNumbers = new ArrayList<>();
          
          if (verse.arabicText != null && verse.ayah == 1 && sura != 1 && sura != 9) {
            rows.add(new TranslationViewRow(TranslationViewRow.Type.BASMALLAH, verse));
          }
        }
        
        if (verse.arabicText != null) {
          String rawAyahText = ArabicBasmallahHelper.getAyahWithoutBasmallah(
              verse.sura, verse.ayah, verse.arabicText
          );
          
          int start = currentSuraText.length();
          currentSuraText.append(rawAyahText.trim());
          currentSuraText.append("\u00A0").append(toArabicDigits(verse.ayah));
          currentSuraText.append(" ");
          int end = currentSuraText.length() - 1;
          ayahRanges.add(new kotlin.ranges.IntRange(start, end));
          ayahIds.add(verse.ayahId);
          ayahNumbers.add(verse.ayah);
        }
      }
      
      if (currentSuraText != null && currentSuraText.length() > 0) {
        SpannableString finalStr = new SpannableString(currentSuraText);
        for (int k = 0; k < ayahRanges.size(); k++) {
          finalStr.setSpan(new AyahIdSpan(suraHeaderVerse.sura, ayahNumbers.get(k), ayahIds.get(k)), ayahRanges.get(k).getStart(), ayahRanges.get(k).getEndInclusive() + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        rows.add(new TranslationViewRow(TranslationViewRow.Type.QURAN_TEXT, suraHeaderVerse, finalStr, -1, null, null, true, ayahRanges));
        rows.add(new TranslationViewRow(TranslationViewRow.Type.SPACER, suraHeaderVerse));
      }

      if (isFrontispiece && suraHeaderVerse != null) {
        rows.add(new TranslationViewRow(TranslationViewRow.Type.FOOTER_ORNAMENT, suraHeaderVerse));
      }
    } else {
      for (int i = 0, size = verses.size(); i < size; i++) {
        QuranAyahInfo verse = verses.get(i);
        int sura = verse.sura;
        if (sura != currentSura) {
          if (verse.ayah == 1 || isFrontispiece) {
            rows.add(new TranslationViewRow(TranslationViewRow.Type.SURA_HEADER, verse,
                hostDeps.getSuraName(getContext(), sura, true),
                hostDeps.getSuraListMetaString(getContext(), sura)));
          }
          currentSura = sura;
        }

        if (verse.arabicText != null && verse.ayah == 1 && sura != 1 && sura != 9) {
          rows.add(new TranslationViewRow(TranslationViewRow.Type.BASMALLAH, verse));
        }

        if (verse.arabicText != null) {
          rows.add(new TranslationViewRow(TranslationViewRow.Type.QURAN_TEXT, verse));
        }

        final LocalTranslation[] sortedTranslations = Arrays.copyOf(translations, translations.length);
        Arrays.sort(sortedTranslations, new LocalTranslationDisplaySort());

        for (int j = 0; j < sortedTranslations.length; j++) {
          final TranslationMetadata metadata = findText(verse.texts, (int) sortedTranslations[j].getId());
          CharSequence text = metadata != null ? metadata.getText() : "";
          if (!TextUtils.isEmpty(text)) {
            if (wantTranslationHeaders) {
              rows.add(
                  new TranslationViewRow(TranslationViewRow.Type.TRANSLATOR,
                      verse,
                      sortedTranslations[j].resolveTranslatorName()));
            }
            rows.add(new TranslationViewRow(
                TranslationViewRow.Type.TRANSLATION_TEXT, verse, text, j,
                metadata == null ? null : metadata.getLink(),
                metadata == null ? null : metadata.getLinkPageNumber(),
                "ar".equals(sortedTranslations[j].getLanguageCode()),
                metadata == null ? Collections.emptyList() : metadata.getAyat(),
                metadata == null ? Collections.emptyList() : metadata.getFootnotes()
                ));
          }
        }

        rows.add(new TranslationViewRow(TranslationViewRow.Type.SPACER, verse));
      }
    }

    localTranslations = translations;
    translationAdapter.applyStyleSettings(styleSettings);
    translationAdapter.setLocalTranslations(translations);
    translationAdapter.setData(rows);
    translationAdapter.notifyDataSetChanged();
    if (wasFrontispiece != isFrontispiece || !translationRecycler.canScrollVertically(-1)) {
      layoutManager.scrollToPositionWithOffset(0, 0);
    }
    lastReportedVisibleAyahId = -1;
    lastReportedAtBottom = null;
    post(this::dispatchScrollMetrics);
  }

  public void refresh() {
    translationAdapter.refresh(TranslationViewHostProvider.INSTANCE.resolve(getContext()).currentStyleSettings(getContext()));
  }

  public void setBookmarkedAyahs(@NonNull java.util.Set<Integer> bookmarkedAyahIds) {
    translationAdapter.setBookmarkedAyahs(bookmarkedAyahIds);
  }

  public void setTranslationClickedListener(OnClickListener listener) {
    onClickListener = listener;
  }

  @Override
  public void onJumpToAyah(@NonNull SuraAyah target, int page) {
    TranslationViewHostProvider.INSTANCE.resolve(getContext()).onJumpToAyah(getContext(), target, page);
  }

  public void highlightAyah(SuraAyah suraAyah, int ayahId, HighlightType highlightType) {
    final TranslationViewDependencies hostDeps = TranslationViewHostProvider.INSTANCE.resolve(getContext());
    if (hostDeps.isSelectionHighlight(highlightType)) {
      selectedAyah = suraAyah;
      selectedAyahId = ayahId;
      selectedAyahIds.clear();
      if (ayahId > 0) {
        selectedAyahIds.add(ayahId);
      }
    } else if (selectedAyah != null) {
      hideMenu();
    }

    if (shouldHandleHighlightType(highlightType)) {
      translationAdapter.setHighlightedAyah(ayahId, highlightType);
    }
  }

  public void highlightAyat(Set<Integer> ayahIds, HighlightType highlightType) {
    final TranslationViewDependencies hostDeps = TranslationViewHostProvider.INSTANCE.resolve(getContext());
    if (hostDeps.isSelectionHighlight(highlightType)) {
      selectedAyahIds.clear();
      if (ayahIds != null) {
        selectedAyahIds.addAll(ayahIds);
      }
    }
    if (shouldHandleHighlightType(highlightType)) {
      translationAdapter.highlightAyat(ayahIds, highlightType);
    }
  }

  private boolean shouldHandleHighlightType(HighlightType highlightType) {
    final TranslationViewDependencies hostDeps = TranslationViewHostProvider.INSTANCE.resolve(getContext());
    return hostDeps.isAudioHighlight(highlightType) || hostDeps.isSelectionHighlight(highlightType);
  }

  private void clearSelectionTracking() {
    selectedAyah = null;
    selectedAyahId = -1;
    selectedAyahIds.clear();
    translationAdapter.clearLongPressPoint();
  }

  private void restoreSelectionHighlight() {
    if (selectedAyahIds.size() > 1) {
      translationAdapter.highlightAyat(
          new HashSet<>(selectedAyahIds), TranslationHighlightTypes.SELECTION);
    } else if (!selectedAyahIds.isEmpty()) {
      int onlyId = selectedAyahIds.iterator().next();
      translationAdapter.setHighlightedAyah(onlyId, TranslationHighlightTypes.SELECTION);
    } else if (selectedAyah != null && selectedAyahId > 0) {
      translationAdapter.setHighlightedAyah(selectedAyahId, TranslationHighlightTypes.SELECTION);
    }
  }

  private void hideMenu() {
    clearSelectionTracking();
    if (pageController != null) {
      pageController.endAyahMode();
    }
  }

  public void unhighlightAyah(HighlightType highlightType) {
    final TranslationViewDependencies hostDeps = TranslationViewHostProvider.INSTANCE.resolve(getContext());
    if (hostDeps.isSelectionHighlight(highlightType)) {
      clearSelectionTracking();
    }

    if (shouldHandleHighlightType(highlightType)) {
      translationAdapter.unhighlight();
      restoreSelectionHighlight();
    }
  }

  public void unhighlightAyat(HighlightType highlightType) {
    final TranslationViewDependencies hostDeps = TranslationViewHostProvider.INSTANCE.resolve(getContext());
    if (hostDeps.isSelectionHighlight(highlightType)) {
      clearSelectionTracking();
    }

    if (shouldHandleHighlightType(highlightType)) {
      translationAdapter.unhighlight();
      restoreSelectionHighlight();
    }
  }

  @Override
  public void onClick(View v) {
    if (hasActiveSelection()) {
      onDeselectAndToggleActionBar();
      return;
    }

    TactileFeedback.click(this);
    if (onClickListener != null) {
      onClickListener.onClick(v);
    }
  }

  private TranslationMetadata findText(List<TranslationMetadata> texts, Integer translationId) {
    for (TranslationMetadata text : texts) {
      if (translationId.equals(text.getLocalTranslationId())) {
        return text;
      }
    }
    return null;
  }

  @Nullable
  public QuranAyahInfo getQuranAyahInfo(int sura, int ayah) {
    if (selectedAyah != null && selectedAyah.sura == sura && selectedAyah.ayah == ayah) {
      return translationAdapter.highlightedAyahInfo();
    } else {
      return null;
    }
  }

  @Nullable
  public LocalTranslation[] getLocalTranslations() {
    return localTranslations;
  }

  public SelectionIndicator getToolbarPosition(int sura, int ayah) {
    return toSelectionIndicator(translationAdapter.getSelectedVersePopupAnchor(sura, ayah));
  }

  public SelectionIndicator getToolbarPosition() {
    return toSelectionIndicator(translationAdapter.getSelectedVersePopupAnchor());
  }

  private SelectionIndicator toSelectionIndicator(@Nullable AyahPopupAnchor anchor) {
    if (anchor == null) {
      return SelectionIndicator.None.INSTANCE;
    }

    // for dual screen tablet mode, we need to add the view's x (so clicks on the
    // right page properly show on the right page and not on the left one).
    final int[] positionOnScreen = new int[2];
    getLocationOnScreen(positionOnScreen);
    final int xOffset = positionOnScreen[0];
    final float density = getResources().getDisplayMetrics().density;

    if (anchor.getCenterOnScreen()) {
      final float centerX = xOffset + anchor.getX();
      // SelectionItemPosition places the toolbar above rect.top by toolbarHeight (~54dp),
      // so offsetting rect bottom by half toolbarHeight centers the bar vertically on screen.
      final float rectBottom = anchor.getY() + (27f * density);
      final SelectionRectangle centerRect = new SelectionRectangle(
          centerX - 1f,
          rectBottom,
          centerX + 1f,
          rectBottom
      );
      return new SelectionIndicator.SelectedItemPosition(centerRect, centerRect, 0f, 0f);
    }

    // Left-align the horizontal action toolbar with safe margin (16dp) so it never clips off-screen
    final int safeLeftX = xOffset + (int) (16 * density);

    return new SelectionIndicator.SelectedPointPosition(
        safeLeftX,
        anchor.getY(),
        0f,
        0f
    );
  }

  /**
   * This method updates the toolbar position when an ayah is selected
   * This method is called from the onScroll listener, and as thus must make sure not to ask
   * the RecyclerView to change anything (otherwise, it will result in a crash, as methods to
   * update the RecyclerView cannot be called amidst scrolling or computing of a layout).
   */
  private void updateAyahToolBarPosition() {
    if (pageController != null) {
      pageController.onScrollChanged(0);
    }
  }

  public boolean hasActiveSelection() {
    return selectedAyah != null || translationAdapter.hasSelection();
  }

  @Override
  public void onDeselectAndToggleActionBar() {
    hideMenu();
    selectedAyah = null;
    selectedAyahId = -1;
    translationAdapter.unhighlight();
    if (pageController != null) {
      pageController.endAyahMode();
    }
    TactileFeedback.click(this);
    if (onClickListener != null) {
      onClickListener.onClick(this);
    }
  }

  @Override
  public void onVerseSelected(@NonNull QuranAyahInfo ayahInfo) {
    final SuraAyah suraAyah = new SuraAyah(ayahInfo.sura, ayahInfo.ayah);
    selectedAyah = suraAyah;
    selectedAyahId = ayahInfo.ayahId;
    selectedAyahIds.clear();
    if (ayahInfo.ayahId > 0) {
      selectedAyahIds.add(ayahInfo.ayahId);
    }
    TactileFeedback.click(this);
    if (pageController != null) {
      pageController.handleSingleTap(suraAyah);
    }
  }

  private void disallowAncestorsIntercept(View view, boolean disallow) {
    android.view.ViewParent parent = view.getParent();
    while (parent != null) {
      parent.requestDisallowInterceptTouchEvent(disallow);
      parent = parent.getParent();
    }
  }

  private QuranAyahInfo findAyahInfoForId(int ayahId) {
    if (ayahId <= 0) return null;
    for (int i = 0; i < translationAdapter.getItemCount(); i++) {
      TranslationViewRow row = translationAdapter.getItemAt(i);
      if (row != null && row.getAyahInfo() != null && row.getAyahInfo().ayahId == ayahId) {
        return row.getAyahInfo();
      }
    }
    return null;
  }

  @Override
  public void onVerseDragStarted(@NonNull QuranAyahInfo ayahInfo) {
    if (selectedAyah != null) {
      hideMenu();
    }
    if (selectedAyahId <= 0) {
      selectedAyah = null;
      selectedAyahId = -1;
      translationAdapter.unhighlight();
      if (pageController != null) {
        pageController.endAyahMode();
      }
    }
  }

  @Override
  public void onVerseLongPressed(@NonNull QuranAyahInfo ayahInfo) {
    if (isDraggingRows) return;

    kotlin.Pair<Integer, Integer> existingRange = translationAdapter.getSelectionMinMaxIds();
    int baseMin = (existingRange != null) ? existingRange.getFirst() : ayahInfo.ayahId;
    int baseMax = (existingRange != null) ? existingRange.getSecond() : ayahInfo.ayahId;

    isDraggingRows = true;
    rowDragBaseMinId = baseMin;
    rowDragBaseMaxId = baseMax;
    rowDragStartAyah = ayahInfo;
    rowDragLastAyah = ayahInfo;
    disallowAncestorsIntercept(translationRecycler, true);
    TactileFeedback.longPress(translationRecycler);

    int minId = Math.min(baseMin, ayahInfo.ayahId);
    int maxId = Math.max(baseMax, ayahInfo.ayahId);
    Set<Integer> range = new HashSet<>();
    for (int id = minId; id <= maxId; id++) {
      range.add(id);
    }
    translationAdapter.highlightAyat(range, TranslationHighlightTypes.SELECTION);
  }

  private void handleRowDragMove(float x, float y) {
    if (!isDraggingRows || rowDragStartAyah == null) return;
    View child = translationRecycler.findChildViewUnder(x, y);
    if (child != null) {
      int pos = translationRecycler.getChildAdapterPosition(child);
      if (pos != RecyclerView.NO_POSITION && pos < translationAdapter.getItemCount()) {
        TranslationViewRow row = translationAdapter.getItemAt(pos);
        if (row != null && row.getAyahInfo() != null &&
            row.getType() != TranslationViewRow.Type.SURA_HEADER &&
            row.getType() != TranslationViewRow.Type.BASMALLAH &&
            row.getType() != TranslationViewRow.Type.SPACER &&
            row.getType() != TranslationViewRow.Type.FOOTER_ORNAMENT) {
          QuranAyahInfo current = row.getAyahInfo();
          if (rowDragLastAyah == null || current.ayahId != rowDragLastAyah.ayahId) {
            rowDragLastAyah = current;
            TactileFeedback.dragTick(translationRecycler);
            int minId = Math.min(rowDragBaseMinId, Math.min(rowDragStartAyah.ayahId, current.ayahId));
            int maxId = Math.max(rowDragBaseMaxId, Math.max(rowDragStartAyah.ayahId, current.ayahId));
            Set<Integer> range = new HashSet<>();
            for (int id = minId; id <= maxId; id++) {
              range.add(id);
            }
            translationAdapter.highlightAyat(range, TranslationHighlightTypes.SELECTION);
          }
        }
      }
    }
    // Auto-scroll near top or bottom edges
    if (y < 120 && translationRecycler.canScrollVertically(-1)) {
      translationRecycler.scrollBy(0, -25);
    } else if (y > translationRecycler.getHeight() - 120 && translationRecycler.canScrollVertically(1)) {
      translationRecycler.scrollBy(0, 25);
    }
  }

  private void finishRowDrag() {
    if (!isDraggingRows) return;
    isDraggingRows = false;
    disallowAncestorsIntercept(translationRecycler, false);

    if (rowDragStartAyah != null && rowDragLastAyah != null) {
      TactileFeedback.selectionEnd(translationRecycler);
      int minId = Math.min(rowDragBaseMinId, Math.min(rowDragStartAyah.ayahId, rowDragLastAyah.ayahId));
      int maxId = Math.max(rowDragBaseMaxId, Math.max(rowDragStartAyah.ayahId, rowDragLastAyah.ayahId));
      QuranAyahInfo startInfo = findAyahInfoForId(minId);
      QuranAyahInfo endInfo = findAyahInfoForId(maxId);
      if (startInfo == null) startInfo = rowDragStartAyah;
      if (endInfo == null) endInfo = rowDragLastAyah;

      selectedAyah = new SuraAyah(endInfo.sura, endInfo.ayah);
      selectedAyahId = endInfo.ayahId;
      selectedAyahIds.clear();
      for (int id = minId; id <= maxId; id++) {
        selectedAyahIds.add(id);
      }
      if (pageController != null) {
        if (minId == maxId) {
          pageController.handleSingleTap(selectedAyah);
        } else {
          pageController.handleAyahRange(
              new SuraAyah(startInfo.sura, startInfo.ayah),
              new SuraAyah(endInfo.sura, endInfo.ayah)
          );
        }
      }
    }
    rowDragStartAyah = null;
    rowDragLastAyah = null;
  }

  @Override
  public void onVerseRangeSelected(@NonNull QuranAyahInfo start, @NonNull QuranAyahInfo end) {
    selectedAyah = new SuraAyah(end.sura, end.ayah);
    selectedAyahId = end.ayahId;
    int minId = Math.min(start.ayahId, end.ayahId);
    int maxId = Math.max(start.ayahId, end.ayahId);
    Set<Integer> range = new HashSet<>();
    for (int id = minId; id <= maxId; id++) {
      range.add(id);
    }
    selectedAyahIds.clear();
    selectedAyahIds.addAll(range);
    translationAdapter.highlightAyat(range, TranslationHighlightTypes.SELECTION);
    if (pageController != null) {
      if (start.ayahId == end.ayahId) {
        pageController.handleSingleTap(selectedAyah);
      } else {
        pageController.handleAyahRange(
            new SuraAyah(start.sura, start.ayah),
            new SuraAyah(end.sura, end.ayah)
        );
      }
    }
  }

  public int findFirstCompletelyVisibleItemPosition() {
    return layoutManager.findFirstCompletelyVisibleItemPosition();
  }

  public void setScrollPosition(int position) {
    layoutManager.scrollToPosition(position);
  }

  public void scrollToAyah(int sura, int ayah) {
    int position = translationAdapter.findPositionForAyah(sura, ayah);
    if (position >= 0) {
      TranslationViewRow targetRow = translationAdapter.getItemAt(position);
      layoutManager.scrollToPositionWithOffset(position, 48);
      if (targetRow != null && targetRow.getType() == TranslationViewRow.Type.QURAN_TEXT &&
          targetRow.getData() instanceof Spanned) {
        Spanned spanned = (Spanned) targetRow.getData();
        post(() -> {
          View child = layoutManager.findViewByPosition(position);
          if (child != null) {
            View tvRaw = child.findViewById(R.id.text);
            if (tvRaw instanceof android.widget.TextView) {
              android.widget.TextView tv = (android.widget.TextView) tvRaw;
              android.text.Layout layout = tv.getLayout();
              AyahIdSpan[] spans = spanned.getSpans(0, spanned.length(), AyahIdSpan.class);
              if (layout != null && spans != null) {
                for (AyahIdSpan span : spans) {
                  if (span.sura == sura && span.ayah == ayah) {
                    int spanStart = Math.max(0, Math.min(layout.getText().length(), spanned.getSpanStart(span)));
                    int lineTop = layout.getLineTop(layout.getLineForOffset(spanStart));
                    int tvTopInChild = (tv == child) ? 0 : tv.getTop();
                    int offsetPx = 48 - (tvTopInChild + tv.getTotalPaddingTop() + lineTop);
                    layoutManager.scrollToPositionWithOffset(position, offsetPx);
                    break;
                  }
                }
              }
            }
          }
          dispatchScrollMetrics();
        });
      } else {
        post(this::dispatchScrollMetrics);
      }
    }
  }

  public static class AyahIdSpan {
    public final int sura;
    public final int ayah;
    public final int ayahId;

    AyahIdSpan(int sura, int ayah, int ayahId) {
      this.sura = sura;
      this.ayah = ayah;
      this.ayahId = ayahId;
    }
  }

  @Override
  public boolean dispatchTouchEvent(MotionEvent ev) {
    final int action = ev.getActionMasked();
    if (ev.getPointerCount() > 1) {
      disallowAncestorsIntercept(this, true);
    }
    if (scaleGestureDetector != null) {
      scaleGestureDetector.onTouchEvent(ev);
      if (scaleGestureDetector.isInProgress()) {
        disallowAncestorsIntercept(this, true);
        return true;
      }
    }
    if (doubleTapDetector != null) {
      doubleTapDetector.onTouchEvent(ev);
    }
    boolean handled = super.dispatchTouchEvent(ev);
    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
      disallowAncestorsIntercept(this, false);
    }
    return handled;
  }

  private void adjustFontSizes(int direction) {
    TranslationViewDependencies hostDeps = TranslationViewHostProvider.INSTANCE.resolve(getContext());
    TranslationViewStyleSettings settings = hostDeps.currentStyleSettings(getContext());
    int currentTranslationSize = settings.getTranslationTextSize();
    int currentAyahSize = settings.getAyahTextSize();

    int newTranslationSize = currentTranslationSize + direction;
    int newAyahSize = currentAyahSize + direction;

    newTranslationSize = Math.max(13, Math.min(28, newTranslationSize));
    newAyahSize = Math.max(16, Math.min(34, newAyahSize));

    if (newTranslationSize != currentTranslationSize || newAyahSize != currentAyahSize) {
      hostDeps.updateTextSizes(getContext(), newAyahSize, newTranslationSize);
      hostDeps.onRefreshPages(getContext());
      translationAdapter.refresh(hostDeps.currentStyleSettings(getContext()));
    }
  }

  private static final java.text.NumberFormat arabicNumberFormat = java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("ar-u-nu-arab"));

  private static String toArabicDigits(int number) {
    return arabicNumberFormat.format(number);
  }
}
