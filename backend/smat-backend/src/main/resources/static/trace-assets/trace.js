
const $ = id => document.getElementById(id);

const token = window.location.pathname
    .split('/')
    .filter(Boolean)
    .pop();

const tokenPattern =
    /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

const activityLabels = {

    WATERING: 'Tưới nước',
    FERTILIZING: 'Bón phân',
    SPRAYING: 'Bảo vệ thực vật',
    PRUNING: 'Cắt tỉa',
    WEEDING: 'Làm cỏ',
    PLANTING: 'Trồng cây',
    HARVESTING: 'Thu hoạch',
    OTHER: 'Hoạt động khác'

};

const productLabels = {

    FRESH: 'Quả tươi',
    DRIED: 'Sản phẩm khô',
    DRY: 'Sản phẩm khô',
    PROCESSED: 'Đã sơ chế',
    OTHER: 'Dạng khác'

};

function setText(id, value) {

    $(id).textContent =
        value == null || value === ''

            ? 'Chưa công bố'

            : String(value);

}

function formatDate(value) {

    if (!value) return 'Chưa công bố';

    const text = String(value);

    // Ngày nghiệp vụ không cần đổi múi giờ.
    if (/^\d{4}-\d{2}-\d{2}$/.test(text)) {

        const [year, month, day] =
            text.split('-');

        return `${day}/${month}/${year}`;
    }

    const date = new Date(value);

    if (Number.isNaN(date.getTime())) {

        return 'Chưa công bố';
    }

    return new Intl.DateTimeFormat('vi-VN', {

        timeZone: 'Asia/Ho_Chi_Minh'

    }).format(date);

}

function formatQuantity(value) {

    if (value == null || value === '') {
        return 'Chưa công bố';
    }

    const number = Number(value);

    if (!Number.isFinite(number) || number < 0) {

        return 'Chưa công bố';
    }

    return new Intl.NumberFormat('vi-VN', {

        maximumFractionDigits: 3

    }).format(number) + ' kg';

}

function showStatus(title, message, retry = false) {

    $('traceContent').hidden = true;

    $('statusPanel').hidden = false;

    setText('statusTitle', title);

    setText('statusMessage', message);

    $('retryButton').hidden = !retry;

    // Xóa nội dung cũ nếu hồ sơ hết hiệu lực.
    $('timeline').replaceChildren();

    $('gallery').replaceChildren();

    $('heroPhoto').hidden = true;

    $('heroPhoto').removeAttribute('src');

    $('largePhoto').removeAttribute('src');

    if ($('photoDialog').open) {

        $('photoDialog').close();
    }
}

function photoUrl(photoId) {

    return `/api/v1/public/trace/`
        + `${encodeURIComponent(token)}`
        + `/photos/${encodeURIComponent(photoId)}`;

}

function createPhoto(photoId) {

    const button =
        document.createElement('button');

    button.className = 'photo-button';

    button.type = 'button';

    button.setAttribute(
        'aria-label',
        'Xem ảnh minh chứng'
    );

    const image =
        document.createElement('img');

    image.src = photoUrl(photoId);

    image.alt = 'Hình ảnh minh chứng';

    image.loading = 'lazy';

    image.decoding = 'async';

    image.addEventListener('error', () => {

        button.replaceChildren();

        button.textContent = 'Ảnh không khả dụng';

        button.disabled = true;
    });

    button.appendChild(image);

    button.addEventListener('click', () => {

        $('largePhoto').src = photoUrl(photoId);

        $('photoDialog').showModal();
    });

    return button;
}

function createTimelineItem(item) {

    const article =
        document.createElement('article');

    article.className = 'timeline-item';

    const date =
        document.createElement('div');

    date.className = 'timeline-date';

    date.textContent = formatDate(item.date);

    const title =
        document.createElement('h3');

    title.textContent = item.title;

    article.append(date, title);

    if (item.photos?.length) {

        const images =
            document.createElement('div');

        images.className = 'gallery';

        for (const photo of item.photos) {

            images.appendChild(
                createPhoto(photo.id)
            );
        }

        article.appendChild(images);
    }

    return article;
}

function renderTimeline(data, publishedAt) {

    const timeline = $('timeline');

    timeline.replaceChildren();

    const items = [];

    if (data.plantedDate) {

        items.push({

            date: data.plantedDate,

            title: 'Thiết lập cây trồng',

            photos: [],

            order: 0

        });
    }

    for (const log of data.timeline ?? []) {

        items.push({

            date: log.date,

            title:
                activityLabels[log.activityType]
                ?? 'Hoạt động canh tác',

            photos: log.photos ?? [],

            order: 1

        });
    }

    for (const harvest of data.harvests ?? []) {

        items.push({

            date: harvest.harvestDate,

            title: 'Thu hoạch - '
                + formatQuantity(harvest.quantityKg),

            photos: [],

            order: 2

        });
    }

    if (publishedAt) {

        items.push({

            date: publishedAt,

            title: 'Công bố hồ sơ truy xuất',

            photos: [],

            order: 3

        });
    }

    items.sort((a, b) =>

        String(a.date ?? '')
            .localeCompare(String(b.date ?? ''))

        || a.order - b.order

    );

    if (items.length === 0) {

        timeline.textContent =
            'Chưa có hành trình được công bố';

        return;
    }

    for (const item of items) {

        timeline.appendChild(
            createTimelineItem(item)
        );
    }
}

function renderGallery(data) {

    const gallery = $('gallery');

    gallery.replaceChildren();

    const ids = new Set();

    for (const log of data.timeline ?? []) {

        for (const photo of log.photos ?? []) {

            if (Number.isSafeInteger(photo.id)
                && photo.id > 0) {

                ids.add(photo.id);
            }
        }
    }

    for (const id of ids) {

        gallery.appendChild(createPhoto(id));
    }

    $('gallerySection').hidden = ids.size === 0;

    const firstPhotoId = [...ids][0];

    const hero = $('heroPhoto');

    if (firstPhotoId) {

        hero.alt = 'Hình ảnh minh chứng tại vườn';

        hero.onerror = () => {

            hero.hidden = true;
        };

        hero.src = photoUrl(firstPhotoId);

        hero.hidden = false;

    } else {

        hero.hidden = true;

        hero.removeAttribute('src');
    }
}

function renderTrace(result) {

    const data = result.data;

    setText(
        'cropName',
        data.cropName ?? 'Nông sản'
    );

    setText(
        'batchCode',
        `Mã lô: ${data.batchCode ?? 'Chưa công bố'}`
    );

    setText(
        'totalQuantity',
        formatQuantity(data.totalQuantityKg)
    );

    setText(
        'productForm',
        productLabels[data.productForm]
    );

    setText(
        'plantedDate',
        formatDate(data.plantedDate)
    );

    setText('seasonYear', data.seasonYear);

    setText('farmName', data.farmName);

    setText('plotName', data.plotName);

    $('originSection').hidden = ![data.farmName, data.plotName, data.cropName, data.varietyName, data.cycleName].some(Boolean);

    setText('originCropName', data.cropName);

    setText('varietyName', data.varietyName);

    setText('cycleName', data.cycleName);

    setText(
        'publicationVersion',
        result.publicationVersion
    );

    setText(
        'publishedAt',
        formatDate(result.publishedAt)
    );

    renderTimeline(data, result.publishedAt);

    renderGallery(data);

    $('statusPanel').hidden = true;

    $('traceContent').hidden = false;
}

let loading = false;

async function loadTrace() {

    if (loading) return;

    if (!tokenPattern.test(token ?? '')) {

        showStatus(

            'Mã truy xuất không hợp lệ',

            'Vui lòng kiểm tra hoặc quét lại mã QR.'

        );

        return;
    }

    loading = true;

    showStatus(

        'Đang tải hồ sơ...',

        'Đang kết nối hệ thống truy xuất.'

    );

    const controller = new AbortController();

    const timeout = setTimeout(

        () => controller.abort(),

        15000
    );

    try {

        const response = await fetch(

            `/api/v1/public/trace/`
            + encodeURIComponent(token),

            {
                cache: 'no-store',
                signal: controller.signal
            }
        );

        if (response.status === 404) {

            showStatus(

                'Không tìm thấy hồ sơ',

                'Mã truy xuất không tồn tại.'

            );

            return;
        }

        if (!response.ok) {

            throw new Error(
                `HTTP ${response.status}`
            );
        }

        const result = await response.json();

        if (result.available !== true
            || result.status !== 'PUBLISHED') {

            showStatus(

                result.status === 'REVOKED'

                    ? 'Hồ sơ đã bị thu hồi'

                    : 'Hồ sơ không còn hiệu lực',

                'Hiện không thể xem nội dung '
                + 'của hồ sơ truy xuất này.'

            );

            return;
        }

        if (!result.data
            || typeof result.data !== 'object') {

            throw new Error(
                'Invalid traceability response'
            );
        }

        renderTrace(result);

    } catch (error) {

        showStatus(

            'Không thể tải hồ sơ',

            'Vui lòng kiểm tra kết nối mạng '
            + 'và thử lại.',

            true

        );

    } finally {

        clearTimeout(timeout);

        loading = false;
    }
}

$('retryButton')
    .addEventListener('click', loadTrace);

$('closePhoto')
    .addEventListener('click', () => {

        $('photoDialog').close();
    });

$('shareButton')
    .addEventListener('click', async () => {

        const url = window.location.href;

        try {

            if (navigator.share) {

                await navigator.share({

                    title: 'Smart Agri-Tracker',

                    url

                });

            } else if (navigator.clipboard) {

                await navigator.clipboard.writeText(url);

                setText(
                    'shareStatus',
                    'Đã sao chép đường dẫn.'
                );

            } else {

                setText('shareStatus', url);
            }

        } catch (error) {

            if (error.name !== 'AbortError') {

                setText('shareStatus', url);
            }
        }
    });

// Kiểm tra lại khi người dùng quay về trang.
window.addEventListener('pageshow', event => {

    if (event.persisted) loadTrace();
});

document.addEventListener('visibilitychange', () => {

    if (document.visibilityState === 'visible') {

        loadTrace();
    }
});

loadTrace();
