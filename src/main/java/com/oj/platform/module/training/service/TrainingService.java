package com.oj.platform.module.training.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.oj.platform.common.PageResult;
import com.oj.platform.common.exception.BusinessException;
import com.oj.platform.module.problem.entity.Problem;
import com.oj.platform.module.problem.mapper.ProblemMapper;
import com.oj.platform.module.training.dto.ProblemListResp;
import com.oj.platform.module.training.dto.ProblemListSaveReq;
import com.oj.platform.module.training.entity.ProblemList;
import com.oj.platform.module.training.entity.ProblemListItem;
import com.oj.platform.module.training.mapper.ProblemListItemMapper;
import com.oj.platform.module.training.mapper.ProblemListMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TrainingService extends ServiceImpl<ProblemListMapper, ProblemList> {

    private final ProblemListItemMapper problemListItemMapper;
    private final ProblemMapper problemMapper;

    @Transactional
    public Long createList(Long creatorId, ProblemListSaveReq req) {
        ProblemList list = new ProblemList();
        list.setTitle(req.getTitle());
        list.setDescription(req.getDescription());
        list.setCreatorId(creatorId);
        save(list);

        if (req.getProblems() != null) {
            for (int i = 0; i < req.getProblems().size(); i++) {
                ProblemListSaveReq.ListItem item = req.getProblems().get(i);
                ProblemListItem pli = new ProblemListItem();
                pli.setListId(list.getId());
                pli.setProblemId(item.getProblemId());
                pli.setSortOrder(item.getSortOrder() != null ? item.getSortOrder() : i);
                problemListItemMapper.insert(pli);
            }
        }

        return list.getId();
    }

    @Transactional
    public void updateList(Long listId, ProblemListSaveReq req) {
        ProblemList list = getById(listId);
        if (list == null) {
            throw new BusinessException(404, "题单不存在");
        }

        list.setTitle(req.getTitle());
        list.setDescription(req.getDescription());
        updateById(list);

        // Delete old items, insert new
        problemListItemMapper.delete(
                new LambdaQueryWrapper<ProblemListItem>().eq(ProblemListItem::getListId, listId));
        if (req.getProblems() != null) {
            for (int i = 0; i < req.getProblems().size(); i++) {
                ProblemListSaveReq.ListItem item = req.getProblems().get(i);
                ProblemListItem pli = new ProblemListItem();
                pli.setListId(listId);
                pli.setProblemId(item.getProblemId());
                pli.setSortOrder(item.getSortOrder() != null ? item.getSortOrder() : i);
                problemListItemMapper.insert(pli);
            }
        }
    }

    public PageResult<ProblemListResp> listProblemLists(int page, int size) {
        LambdaQueryWrapper<ProblemList> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ProblemList::getIsPublic, 1).orderByDesc(ProblemList::getCreatedAt);
        Page<ProblemList> result = page(new Page<>(page, size), wrapper);

        List<ProblemListResp> records = result.getRecords().stream().map(pl -> {
            ProblemListResp resp = new ProblemListResp();
            resp.setId(pl.getId());
            resp.setTitle(pl.getTitle());
            resp.setDescription(pl.getDescription());
            resp.setCreatorId(pl.getCreatorId());
            resp.setCreatedAt(pl.getCreatedAt());
            return resp;
        }).toList();

        return new PageResult<>(records, result.getTotal(), page, size);
    }

    public ProblemListResp getListDetail(Long listId) {
        ProblemList list = getById(listId);
        if (list == null) {
            throw new BusinessException(404, "题单不存在");
        }

        ProblemListResp resp = new ProblemListResp();
        resp.setId(list.getId());
        resp.setTitle(list.getTitle());
        resp.setDescription(list.getDescription());
        resp.setCreatorId(list.getCreatorId());
        resp.setCreatedAt(list.getCreatedAt());

        List<ProblemListItem> items = problemListItemMapper.selectList(
                new LambdaQueryWrapper<ProblemListItem>()
                        .eq(ProblemListItem::getListId, listId)
                        .orderByAsc(ProblemListItem::getSortOrder));

        if (!items.isEmpty()) {
            List<Long> problemIds = items.stream().map(ProblemListItem::getProblemId).toList();
            List<Problem> problems = problemMapper.selectBatchIds(problemIds);
            Map<Long, Problem> problemMap = problems.stream()
                    .collect(Collectors.toMap(Problem::getId, p -> p));

            resp.setProblems(items.stream().map(item -> {
                ProblemListResp.ProblemItem pi = new ProblemListResp.ProblemItem();
                pi.setProblemId(item.getProblemId());
                pi.setSortOrder(item.getSortOrder());
                Problem p = problemMap.get(item.getProblemId());
                if (p != null) {
                    pi.setTitle(p.getTitle());
                    pi.setDifficulty(p.getDifficulty());
                }
                return pi;
            }).toList());
        }

        return resp;
    }
}
